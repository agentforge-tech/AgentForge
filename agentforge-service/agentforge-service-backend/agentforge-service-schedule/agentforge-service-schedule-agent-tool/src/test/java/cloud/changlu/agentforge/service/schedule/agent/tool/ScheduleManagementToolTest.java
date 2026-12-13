package cloud.changlu.agentforge.service.schedule.agent.tool;

import cloud.changlu.agentforge.service.schedule.agent.context.ScheduleToolPrincipal;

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

        Object result = new ScheduleManagementTool(facade, principal).listTasks(null, null, null);

        assertEquals("ok", result);
        assertEquals(42L, boundUserId.get());
    }
}
