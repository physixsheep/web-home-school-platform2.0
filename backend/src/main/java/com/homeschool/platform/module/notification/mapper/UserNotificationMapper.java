package com.homeschool.platform.module.notification.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.homeschool.platform.module.notification.entity.UserNotification;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface UserNotificationMapper extends BaseMapper<UserNotification> {

    @Update("""
            UPDATE user_notification
            SET is_read = 1, read_at = CURRENT_TIMESTAMP(3)
            WHERE user_id = #{userId}
              AND notice_id = #{noticeId}
              AND is_read = 0
            """)
    int markNoticeRead(
            @Param("userId") Long userId,
            @Param("noticeId") Long noticeId);

    @Update("""
            UPDATE user_notification
            SET is_read = 1, read_at = CURRENT_TIMESTAMP(3)
            WHERE notice_id = #{noticeId} AND is_read = 0
            """)
    int markAllByNotice(@Param("noticeId") Long noticeId);
}
