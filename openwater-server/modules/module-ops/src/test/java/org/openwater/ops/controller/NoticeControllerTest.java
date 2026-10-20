package org.openwater.ops.controller;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.ops.entity.Notice;
import org.openwater.ops.mapper.NoticeMapper;
// 备案（plan ◆ 指令）：块 import 的 org.openwater.security.SecurityContextHolderSetup 在盘上不存在
// （starter-security 无此类）——按 ◆「复制同款内嵌实现，不新建公共类」落文末内嵌静态工具
// （principal=userId/credentials=username，JwtAuthenticationFilter 装配同款），调用点逐字保留；
// org.openwater.security.Token 同因删除。
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 通知公告端点直测（isAdmin→权限码收编后 controller 行为）。
 *
 * <p>备案（plan ◆ 指令，块与真值冲突最小修正）：
 * ① SecurityContext 辅助=文末内嵌 SecurityContextHolderSetup（见 import 处备案）。
 * ② delete 旧源语义=updateById 逻辑删除（deleted=1）非物理 deleteById——stub/verify 以旧源
 * 真值收敛（T4 备案④ updateById 同款），captored update 断言 id/deleted；Result 返回体
 * .getData() 解包（旧源 Result.success 包裹 truth 同款）。
 * ③ latest 同因 .getData() 解包。
 */
class NoticeControllerTest {

    private NoticeController controller;
    private NoticeMapper noticeMapper;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Notice.class);
    }

    @BeforeEach
    void setUp() {
        noticeMapper = mock(NoticeMapper.class);
        controller = new NoticeController(noticeMapper);
        SecurityContextHolderSetup.login(7L, "admin");
    }

    @AfterEach
    void clean() {
        SecurityContextHolderSetup.clear();
    }

    @Test
    void latestReturnsRowsFromMapper() {
        when(noticeMapper.selectList(any())).thenReturn(List.of(new Notice(), new Notice()));
        var data = controller.latest(5).getData(); // 备案③
        assertEquals(2, data.size());
    }

    @Test
    void savePersistsNoticeWithPublisher() {
        Notice n = new Notice();
        n.setTitle("平台维护");
        n.setContent("今晚 22:00 例行维护。");
        when(noticeMapper.insert(any(Notice.class))).thenReturn(1);

        controller.save(n);

        ArgumentCaptor<Notice> captor = ArgumentCaptor.forClass(Notice.class);
        verify(noticeMapper).insert(captor.capture());
        assertEquals("admin", captor.getValue().getPublisher());
    }

    @Test
    void deleteMarksNoticeDeleted() {
        // 备案②：旧源 delete=updateById 逻辑删除（deleted=1）——stub/verify 以旧源真值收敛
        when(noticeMapper.updateById(any(Notice.class))).thenReturn(1);

        Boolean ok = controller.delete(9L).getData();
        assertTrue(ok);

        ArgumentCaptor<Notice> captor = ArgumentCaptor.forClass(Notice.class);
        verify(noticeMapper).updateById(captor.capture());
        assertEquals(9L, captor.getValue().getId());
        assertEquals(1, captor.getValue().getDeleted());
    }

    /**
     * SecurityContext 测试桩（备案①内嵌实现——asset MeterInfoServiceImplTest setUp 同款装配）。
     */
    private static final class SecurityContextHolderSetup {

        private SecurityContextHolderSetup() {
        }

        static void login(long userId, String username) {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(userId, username, List.of()));
        }

        static void clear() {
            SecurityContextHolder.clearContext();
        }
    }
}
