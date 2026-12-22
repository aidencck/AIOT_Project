package com.aiot.common.http;

import com.aiot.common.api.ResultCode;
import com.aiot.common.concurrent.MdcTaskDecorator;
import com.aiot.common.exception.BusinessException;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * 统一跨服务调用执行器：超时、重试、熔断
 */
@Component
public class CrossServiceHttpExecutor {

    private final CrossServiceHttpProperties properties;
    private final Map<String, SimpleCircuitBreaker> circuitBreakers = new ConcurrentHashMap<>();

    /** MDC（traceId）跨线程透传：装饰提交到公共线程池的阻塞任务，避免 traceId 丢失。 */
    private final MdcTaskDecorator mdcTaskDecorator = new MdcTaskDecorator();
    private final Executor mdcAwareExecutor =
            command -> ForkJoinPool.commonPool().execute(mdcTaskDecorator.decorate(command));

    public CrossServiceHttpExecutor(CrossServiceHttpProperties properties) {
        this.properties = properties;
    }

    public <T> T execute(String circuitKey, Supplier<Mono<T>> requestSupplier) {
        SimpleCircuitBreaker breaker = circuitBreakers.computeIfAbsent(
                circuitKey,
                key -> new SimpleCircuitBreaker(
                        properties.getCircuitBreakerFailureThreshold(),
                        properties.getCircuitBreakerOpenMs()
                )
        );
        breaker.preCheck();
        try {
            T result = requestSupplier.get()
                    .timeout(Duration.ofMillis(properties.getTimeoutMs()))
                    .retryWhen(Retry.backoff(
                                    properties.getMaxRetries(),
                                    Duration.ofMillis(properties.getRetryBackoffMs())
                            )
                            .filter(this::shouldRetry)
                            .onRetryExhaustedThrow((spec, signal) -> signal.failure()))
                    .block();
            breaker.onSuccess();
            return result;
        } catch (RuntimeException ex) {
            breaker.onFailure();
            throw ex;
        }
    }

    public <T> T executeBlocking(String circuitKey, Supplier<T> requestSupplier) {
        SimpleCircuitBreaker breaker = circuitBreakers.computeIfAbsent(
                circuitKey,
                key -> new SimpleCircuitBreaker(
                        properties.getCircuitBreakerFailureThreshold(),
                        properties.getCircuitBreakerOpenMs()
                )
        );
        breaker.preCheck();
        try {
            T result = CompletableFuture.supplyAsync(requestSupplier, mdcAwareExecutor)
                    .get(properties.getTimeoutMs(), TimeUnit.MILLISECONDS);
            breaker.onSuccess();
            return result;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            breaker.onFailure();
            throw new IllegalStateException("跨服务调用被中断", ex);
        } catch (TimeoutException ex) {
            breaker.onFailure();
            throw new BusinessException(ResultCode.FAILED, "跨服务调用超时");
        } catch (ExecutionException ex) {
            breaker.onFailure();
            Throwable cause = ex.getCause();
            if (cause instanceof BusinessException) {
                throw (BusinessException) cause;
            }
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            throw new IllegalStateException("跨服务调用失败", cause);
        }
    }

    private boolean shouldRetry(Throwable throwable) {
        if (throwable instanceof BusinessException) {
            return false;
        }
        return true;
    }

    static class SimpleCircuitBreaker {

        private final int failureThreshold;
        private final long openMs;
        private final AtomicInteger consecutiveFailures = new AtomicInteger(0);
        private volatile long openUntilMs = 0L;

        SimpleCircuitBreaker(int failureThreshold, long openMs) {
            this.failureThreshold = failureThreshold;
            this.openMs = openMs;
        }

        synchronized void preCheck() {
            long now = System.currentTimeMillis();
            if (now < openUntilMs) {
                throw new BusinessException(ResultCode.FAILED, "跨服务调用已熔断，请稍后重试");
            }
            if (openUntilMs > 0L && now >= openUntilMs) {
                openUntilMs = 0L;
            }
        }

        synchronized void onSuccess() {
            consecutiveFailures.set(0);
            openUntilMs = 0L;
        }

        synchronized void onFailure() {
            int failed = consecutiveFailures.incrementAndGet();
            if (failed >= failureThreshold) {
                openUntilMs = System.currentTimeMillis() + openMs;
                consecutiveFailures.set(0);
            }
        }
    }
}
