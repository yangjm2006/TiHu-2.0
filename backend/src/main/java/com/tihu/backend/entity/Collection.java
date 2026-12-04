package com.tihu.backend.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 图书收藏实体
 */
@Data
@TableName("`collection`")
public class Collection {
    private Long id;
    
    // 用户ID
    private Long userId;
    
    // 图书ID
    private Long bookId;

    // 阅读状态：WANT 想读 / READING 在读 / READ 读过
    private String status;
    
    @TableField(value = "create_time", fill = FieldFill.INSERT)
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createTime;

    // 状态最近一次变化的时间，由数据库默认值和显式更新维护
    @TableField("update_time")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime updateTime;
}

