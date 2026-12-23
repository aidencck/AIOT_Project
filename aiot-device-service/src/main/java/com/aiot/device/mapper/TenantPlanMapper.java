package com.aiot.device.mapper;

import com.aiot.device.entity.TenantPlan;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/** 租户订阅/套餐 Mapper（Implements [T1]，GAP-02）。 */
@Mapper
public interface TenantPlanMapper extends BaseMapper<TenantPlan> {
}
