package com.tihu.backend.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import org.hibernate.annotations.Immutable;

/**
 * 图书-标签关联表（多对多）
 */
@Entity
@Immutable
@Table(name = "book_tag")
@Data
@TableName("`book_tag`")
public class BookTag {
    @Id
    private Long id;
    
    // 图书ID
    @Column(name = "book_id")
    private Long bookId;
    
    // 标签ID
    @Column(name = "tag_id")
    private Long tagId;
}

