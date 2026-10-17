package org.openwater.common.entity;

import org.junit.jupiter.api.Test;

import java.io.Serializable;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BaseEntityTest {

    @Test
    void fieldsShouldRoundTrip() {
        BaseEntity entity = new BaseEntity();
        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 8, 0);
        entity.setId(1L);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        entity.setCreateBy(100L);
        entity.setUpdateBy(200L);
        entity.setDeleted(0);
        entity.setVersion(0);

        assertEquals(1L, entity.getId());
        assertEquals(now, entity.getCreateTime());
        assertEquals(now, entity.getUpdateTime());
        assertEquals(100L, entity.getCreateBy());
        assertEquals(200L, entity.getUpdateBy());
        assertEquals(0, entity.getDeleted());
        assertEquals(0, entity.getVersion());
    }

    @Test
    void equalFieldValuesShouldBeEqualByLombokData() {
        BaseEntity a = new BaseEntity();
        a.setId(1L);
        BaseEntity b = new BaseEntity();
        b.setId(1L);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    void shouldBeSerializable() {
        assertTrue(Serializable.class.isAssignableFrom(BaseEntity.class));
    }
}
