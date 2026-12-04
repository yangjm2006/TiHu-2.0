package com.tihu.backend.repository;

import com.tihu.backend.entity.Tag;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TagRepository extends Repository<Tag, Long> {
    interface BookTagName {
        Long getBookId();
        String getName();
    }

    List<Tag> findAllByOrderByNameAsc();

    @Query("""
        select bt.bookId as bookId, t.name as name
        from BookTag bt, Tag t
        where bt.tagId = t.id and bt.bookId in :bookIds
        order by bt.bookId, bt.id
        """)
    List<BookTagName> findBookTagNames(@Param("bookIds") List<Long> bookIds);
}
