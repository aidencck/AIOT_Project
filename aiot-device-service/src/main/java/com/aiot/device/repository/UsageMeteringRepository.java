package com.aiot.device.repository;

import com.aiot.device.mapper.UsageMeteringMapper;
import org.apache.ibatis.annotations.Mapper;

/** 用量计量仓储（Implements [T1]）。服务层经此访问，隔离 mapper（架构分层约束）。 */
@Mapper
public interface UsageMeteringRepository extends UsageMeteringMapper {
}
