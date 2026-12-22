---
status: archived
owner: 架构组
fact_source: 代码
updated_at: 2026-09-09
---

# AIoT 后端领域驱动设计 (DDD) 与 API 契约定义

## 1. 核心领域划分 (Bounded Contexts)

在 AIoT 平台中，我们将系统划分为以下几个核心限界上下文：

*   **设备领域 (Device Domain)**：核心领域。负责设备生命周期管理、物模型定义、产品分类。
*   **接入领域 (Access Domain)**：支撑领域。负责设备与云端的连接协议（MQTT/HTTP/CoAP）、凭证发放、数据编解码。
*   **影子领域 (Shadow Domain)**：支撑领域。负责维护设备的最新状态缓存（期望状态 vs 报告状态），解决设备离线时的指令下发问题。
*   **规则领域 (Rule Domain)**：核心领域。负责数据流转规则、告警触发条件配置。

---

## 2. 物模型 (Thing Model) 设计规范

物模型是对物理世界中真实设备的数字化抽象，我们将其分为三大核心要素（属性、事件、服务）：

### 2.1 属性 (Properties)
设备运行时的状态信息，通常是可读写的（如温度、开关状态）。

### 2.2 事件 (Events)
设备在运行过程中产生的通知，通常包含特定数据（如高温告警、固件升级完成）。
*   级别：`info` (信息), `alert` (告警), `error` (故障)

### 2.3 服务 (Services)
设备可被调用的复杂功能，通常涉及请求和响应（如重启设备、校准传感器）。

### 2.4 物模型 TSL (Thing Specification Language) JSON 结构示例
我们采用标准化的 JSON 格式定义产品物模型：

```json
{
  "profile": {
    "productId": "PRD-2026-001",
    "productName": "Smart Thermostat V1"
  },
  "properties": [
    {
      "identifier": "temperature",
      "name": "Current Temperature",
      "dataType": {
        "type": "float",
        "specs": {
          "min": "-50.0",
          "max": "100.0",
          "unit": "Celsius"
        }
      },
      "accessMode": "r"
    },
    {
      "identifier": "powerSwitch",
      "name": "Power Switch",
      "dataType": {
        "type": "bool",
        "specs": {
          "0": "Off",
          "1": "On"
        }
      },
      "accessMode": "rw"
    }
  ],
  "events": [
    {
      "identifier": "highTempAlert",
      "name": "High Temperature Alert",
      "type": "alert",
      "outputData": [
        {
          "identifier": "currentTemp",
          "dataType": { "type": "float" }
        }
      ]
    }
  ],
  "services": [
    {
      "identifier": "reboot",
      "name": "Reboot Device",
      "callType": "async",
      "inputData": [
        {
          "identifier": "delaySeconds",
          "dataType": { "type": "int" }
        }
      ],
      "outputData": []
    }
  ]
}
```

---

## 3. 核心 API 契约定义 (RESTful)

> **本文件已归档（status: archived）。** API 端点的唯一事实源（SSOT）为各服务 Controller 源码，
> 由 `scripts/gen_api_manifest.py` 派生端点清单 `scripts/lib/api_endpoints.json`，
> 并以 `docs/api_index.md` 呈现全端点索引。请勿在本文件维护 API 清单——
> 端点增删须改 Controller，再重跑生成器；漂移由 `scripts/check_api_doc_drift.sh` 门禁阻断。

当前端点契约详见：

- 全端点索引：[`docs/api_index.md`](api_index.md)
- 设备域：[`docs/api_device_service.md`](api_device_service.md)
- 空间与用户域：[`docs/api_home_service.md`](api_home_service.md)
- 后台控制台：[`docs/api_admin_console.md`](api_admin_console.md)

---

## 4. MQTT 侧设备端 Topic 契约

设备端与云端 Broker 交互的 Topic 规范定义：

*   **属性上报**：
    *   `Topic`: `/sys/{productId}/{deviceName}/thing/event/property/post`
    *   `Payload`: `{"id":"123", "version":"1.0", "params":{"temperature":25.1}, "method":"thing.event.property.post"}`
*   **属性设置 (云端下发)**：
    *   `Topic`: `/sys/{productId}/{deviceName}/thing/service/property/set`
    *   `Payload`: `{"id":"124", "version":"1.0", "params":{"powerSwitch":1}, "method":"thing.service.property.set"}`
*   **事件上报**：
    *   `Topic`: `/sys/{productId}/{deviceName}/thing/event/{eventId}/post`
    *   `Payload`: `{"id":"125", "version":"1.0", "params":{"currentTemp": 45.0}, "method":"thing.event.highTempAlert.post"}`
