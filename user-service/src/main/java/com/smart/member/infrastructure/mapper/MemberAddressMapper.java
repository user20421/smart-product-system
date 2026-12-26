package com.smart.member.infrastructure.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smart.member.infrastructure.po.MemberAddressEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface MemberAddressMapper extends BaseMapper<MemberAddressEntity> {

    @Update("""
            UPDATE member_address
            SET is_default = 0,
                updated_at = NOW(6)
            WHERE member_id = #{memberId}
              AND deleted = 0
            """)
    int clearDefault(@Param("memberId") Long memberId);
}
