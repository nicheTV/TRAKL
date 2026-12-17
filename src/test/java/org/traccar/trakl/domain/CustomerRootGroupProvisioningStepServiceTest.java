package org.traccar.trakl.domain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class CustomerRootGroupProvisioningStepServiceTest {

    private static final long OPERATION_ID = 10;
    private static final long CUSTOMER_ID = 42;
    private static final long STEP_ID = 20;

    private ProvisioningStepRepository stepRepository;
    private CustomerRootGroupService rootGroupService;
    private CustomerRootGroupProvisioningStepService service;

    @BeforeEach
    public void setUp() {
        stepRepository = mock(ProvisioningStepRepository.class);
        rootGroupService = mock(CustomerRootGroupService.class);
        service = new CustomerRootGroupProvisioningStepService(stepRepository, rootGroupService);
    }

    @Test
    public void pendingStepCreatesAndRecordsRootGroup() throws Exception {
        when(stepRepository.ensureStep(OPERATION_ID, "customer-root-group"))
                .thenReturn(step(TraklProvisioningStepState.PENDING, null, null));
        when(stepRepository.start(STEP_ID)).thenReturn(true);
        when(rootGroupService.ensureRootGroup(CUSTOMER_ID, "Customer 42")).thenReturn(101);
        when(stepRepository.complete(STEP_ID, "GROUP", "101")).thenReturn(true);

        assertEquals(101, service.provision(OPERATION_ID, CUSTOMER_ID, "Customer 42"));

        verify(stepRepository).start(STEP_ID);
        verify(rootGroupService).ensureRootGroup(CUSTOMER_ID, "Customer 42");
        verify(stepRepository).complete(STEP_ID, "GROUP", "101");
    }

    @Test
    public void completedStepRevalidatesRecordedRootGroup() throws Exception {
        when(stepRepository.ensureStep(OPERATION_ID, "customer-root-group"))
                .thenReturn(step(TraklProvisioningStepState.COMPLETED, "GROUP", "101"));
        when(rootGroupService.ensureRootGroup(CUSTOMER_ID, "Customer 42")).thenReturn(101);

        assertEquals(101, service.provision(OPERATION_ID, CUSTOMER_ID, "Customer 42"));

        verify(rootGroupService).ensureRootGroup(CUSTOMER_ID, "Customer 42");
        verify(stepRepository, never()).start(STEP_ID);
        verify(stepRepository, never()).complete(STEP_ID, "GROUP", "101");
    }

    @Test
    public void completedStepRejectsDifferentVerifiedGroup() throws Exception {
        when(stepRepository.ensureStep(OPERATION_ID, "customer-root-group"))
                .thenReturn(step(TraklProvisioningStepState.COMPLETED, "GROUP", "101"));
        when(rootGroupService.ensureRootGroup(CUSTOMER_ID, "Customer 42")).thenReturn(102);

        assertThrows(SecurityException.class,
                () -> service.provision(OPERATION_ID, CUSTOMER_ID, "Customer 42"));
    }

    @Test
    public void reconciliationStepUsesExplicitSafeReentry() throws Exception {
        when(stepRepository.ensureStep(OPERATION_ID, "customer-root-group"))
                .thenReturn(step(TraklProvisioningStepState.RECONCILE_REQUIRED, null, null));
        when(stepRepository.startReconciliation(STEP_ID)).thenReturn(true);
        when(rootGroupService.ensureRootGroup(CUSTOMER_ID, "Customer 42")).thenReturn(101);
        when(stepRepository.complete(STEP_ID, "GROUP", "101")).thenReturn(true);

        assertEquals(101, service.provision(OPERATION_ID, CUSTOMER_ID, "Customer 42"));

        verify(stepRepository).startReconciliation(STEP_ID);
        verify(stepRepository, never()).start(STEP_ID);
        verify(rootGroupService).ensureRootGroup(CUSTOMER_ID, "Customer 42");
    }

    @Test
    public void runningStepIsNotRepeated() throws Exception {
        when(stepRepository.ensureStep(OPERATION_ID, "customer-root-group"))
                .thenReturn(step(TraklProvisioningStepState.RUNNING, null, null));

        assertThrows(IllegalStateException.class,
                () -> service.provision(OPERATION_ID, CUSTOMER_ID, "Customer 42"));

        verify(rootGroupService, never()).ensureRootGroup(CUSTOMER_ID, "Customer 42");
    }

    @Test
    public void rootGroupErrorMarksStepForReconciliation() throws Exception {
        when(stepRepository.ensureStep(OPERATION_ID, "customer-root-group"))
                .thenReturn(step(TraklProvisioningStepState.PENDING, null, null));
        when(stepRepository.start(STEP_ID)).thenReturn(true);
        when(rootGroupService.ensureRootGroup(CUSTOMER_ID, "Customer 42"))
                .thenThrow(new IllegalStateException("Storage outcome is uncertain"));
        when(stepRepository.requireReconciliation(
                STEP_ID, "ROOT_GROUP_RESULT_UNCERTAIN", "Root-group operation requires reconciliation"))
                .thenReturn(true);

        assertThrows(IllegalStateException.class,
                () -> service.provision(OPERATION_ID, CUSTOMER_ID, "Customer 42"));

        verify(stepRepository).requireReconciliation(
                STEP_ID, "ROOT_GROUP_RESULT_UNCERTAIN", "Root-group operation requires reconciliation");
    }

    @Test
    public void failedStepCannotBeAutomaticallyRetried() throws Exception {
        when(stepRepository.ensureStep(OPERATION_ID, "customer-root-group"))
                .thenReturn(step(TraklProvisioningStepState.FAILED, null, null));

        assertThrows(IllegalStateException.class,
                () -> service.provision(OPERATION_ID, CUSTOMER_ID, "Customer 42"));

        verify(rootGroupService, never()).ensureRootGroup(CUSTOMER_ID, "Customer 42");
    }

    private static TraklProvisioningStep step(
            TraklProvisioningStepState state, String targetType, String targetId) {
        return new TraklProvisioningStep(
                STEP_ID, OPERATION_ID, "customer-root-group", state, 1,
                targetType, targetId, null, null);
    }
}
