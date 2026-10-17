package org.openwater.common.result;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageResultTest {

    @Test
    void ofShouldCarryValues() {
        PageResult<String> page = PageResult.of(10, 2, 5, List.of("a", "b"));
        assertEquals(10, page.getTotal());
        assertEquals(2, page.getCurrent());
        assertEquals(5, page.getSize());
        assertEquals(List.of("a", "b"), page.getRecords());
    }

    @Test
    void ofWithNullRecordsShouldUseEmptyList() {
        PageResult<String> page = PageResult.of(0, 1, 10, null);
        assertNotNull(page.getRecords());
        assertTrue(page.getRecords().isEmpty());
    }

    @Test
    void noArgConstructorAndSettersShouldWork() {
        PageResult<String> page = new PageResult<>();
        page.setTotal(1);
        page.setCurrent(1);
        page.setSize(1);
        page.setRecords(List.of("x"));
        assertEquals(1, page.getTotal());
        assertEquals(1, page.getCurrent());
        assertEquals(1, page.getSize());
        assertEquals(List.of("x"), page.getRecords());
    }

    @Test
    void allArgConstructorShouldWork() {
        PageResult<String> page = new PageResult<>(3, 1, 3, List.of("a"));
        assertEquals(3, page.getTotal());
        assertEquals(1, page.getCurrent());
        assertEquals(3, page.getSize());
        assertEquals(List.of("a"), page.getRecords());
    }
}
