package com.tihu.backend.repository;

import com.tihu.backend.dto.BookPreview;
import com.tihu.backend.entity.Book;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BookRepository extends Repository<Book, Long> {
    Optional<Book> findByIdAndIsDeleted(long id, int isDeleted);

    @Query("""
        select new com.tihu.backend.dto.BookPreview(cast(b.id as String), b.title, b.author, b.cover)
        from Book b
        where b.isDeleted = 0
        order by case when b.cover is null or b.cover = '' then 1 else 0 end,
                 b.createTime desc, b.id desc
        """)
    List<BookPreview> findShowcase(Pageable pageable);

    @Query("""
        select b from Book b
        where b.isDeleted = 0 and (b.title like :pattern or b.author like :pattern)
        """)
    Page<Book> search(@Param("pattern") String pattern, Pageable pageable);

    @Query("""
        select b from Book b
        where b.isDeleted = 0 and (b.title like :pattern or b.author like :pattern)
          and (
            select count(distinct t.id) from BookTag bt, Tag t
            where bt.bookId = b.id and bt.tagId = t.id and t.name in :tags
          ) = :tagCount
        """)
    Page<Book> searchWithAllTags(
            @Param("pattern") String pattern,
            @Param("tags") List<String> tags,
            @Param("tagCount") long tagCount,
            Pageable pageable);
}
