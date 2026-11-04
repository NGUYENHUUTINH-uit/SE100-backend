package com.se100.se100backend.dto.admin;

import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * Bọc kết quả phân trang. Không trả thẳng Page của Spring vì cấu trúc JSON của PageImpl không ổn định giữa các phiên bản.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PageResponse<T> {

    List<T> content;
    int page;
    int size;
    long totalElements;
    int totalPages;

    public static <S, T> PageResponse<T> of(Page<S> page, Function<List<S>, List<T>> mapper) {
        return PageResponse.<T>builder()
                .content(mapper.apply(page.getContent()))
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .build();
    }
}
