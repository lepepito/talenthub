package ma.talenthub.shared.web;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Format commun des listes paginées. */
public record PageResponse<T>(List<T> items, int page, int size, long totalElements, int totalPages) {

    private static final int MAX_SIZE = 100;

    public static <S, T> PageResponse<T> of(Page<S> page, Function<? super S, ? extends T> mapper) {
        return new PageResponse<>(page.getContent().stream().<T>map(mapper).toList(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    public static Pageable request(int page, int size, Sort sort) {
        return PageRequest.of(Math.max(0, page), Math.clamp(size, 1, MAX_SIZE), sort);
    }
}
