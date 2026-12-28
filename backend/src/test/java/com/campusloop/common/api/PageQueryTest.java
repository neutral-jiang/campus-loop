package com.campusloop.common.api;

import com.campusloop.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PageQueryTest {

    @Test
    void defaultsToFirstPageAndTenItems() {
        PageQuery query = PageQuery.of(null, null);

        assertThat(query.page()).isEqualTo(1);
        assertThat(query.pageSize()).isEqualTo(10);
    }

    @Test
    void rejectsInvalidPage() {
        assertThatThrownBy(() -> PageQuery.of(0, 10))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectsPageSizeOverOneHundred() {
        assertThatThrownBy(() -> PageQuery.of(1, 101))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void pageResultUsesEmptyListForNullItems() {
        PageResult<String> result = PageResult.of(null, 0, 1, 10);

        assertThat(result.items()).isEmpty();
    }

    @Test
    void pageResultDoesNotExposeMutableList() {
        List<String> source = new ArrayList<>();
        source.add("a");
        PageResult<String> result = PageResult.of(source, 1, 1, 10);
        source.add("b");

        assertThat(result.items()).containsExactly("a");
    }
}
