package com.aiot.device.mapper;

import com.aiot.device.entity.UsageMetering;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/** 用量计量 Mapper（Implements [T1]，GAP-01）。 */
@Mapper
public interface UsageMeteringMapper extends BaseMapper<UsageMetering> {
}
