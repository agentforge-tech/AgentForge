package cloud.changlu.agentforge.service.schedule.tool;

import cloud.changlu.agentforge.service.schedule.tool.spi.ScheduleToolPrincipal;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ScheduleManagementToolTest {

    @Test
    void invokesExistingBusinessFacadeWithTrustedAgentOwner() {
        ScheduleToolFacade facade = mock(ScheduleToolFacade.class);
        when(facade.trustedUserId()).thenReturn(42L);
        AtomicReference<Long> boundUserId = new AtomicReference<>();
        ScheduleToolPrincipal principal =
                new ScheduleToolPrincipal() {
                    @Override
                    public <T> T call(Long trustedUserId, java.util.function.Supplier<T> action) {
                        boundUserId.set(trustedUserId);
                        return action.get();
                    }
                };
        doAnswer(invocation -> "ok")
                .when(facade)
                .listTasks(
                        nullable(String.class), nullable(Integer.class), nullable(Integer.class));

        String result =
                new ScheduleManagementTool(facade, principal, new ObjectMapper())
                        .listTasks(null, null, null);

        assertEquals("ok", result);
        assertEquals(42L, boundUserId.get());
    }

    @Test
    void serializesFacadeMapResultAsJsonString() {
        ScheduleToolFacade facade = mock(ScheduleToolFacade.class);
        when(facade.trustedUserId()).thenReturn(1L);
        ScheduleToolPrincipal principal =
                new ScheduleToolPrincipal() {
                    @Override
                    public <T> T call(Long trustedUserId, java.util.function.Supplier<T> action) {
                        return action.get();
                    }
                };
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<String, Object>();
        data.put("taskId", 7L);
        data.put("pageSize", 10);
        doAnswer(invocation -> data)
                .when(facade)
                .listTasks(
                        nullable(String.class), nullable(Integer.class), nullable(Integer.class));

        String result =
                new ScheduleManagementTool(facade, principal, new ObjectMapper())
                        .listTasks(null, null, null);

        org.junit.jupiter.api.Assertions.assertTrue(result.contains("\"taskId\":7"));
        org.junit.jupiter.api.Assertions.assertTrue(result.contains("\"pageSize\":10"));
    }
}
