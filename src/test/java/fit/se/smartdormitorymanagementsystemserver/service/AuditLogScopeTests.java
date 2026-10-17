package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.*;

import fit.se.smartdormitorymanagementsystemserver.models.AuditLog;
import fit.se.smartdormitorymanagementsystemserver.repository.AuditLogRepository;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AuditLogScopeTests {
    @Test
    void accessControlUsesItsOwnLatestQueryWhileSystemLogKeepsAllCategories() {
        var access = new AuditLog();
        access.setCategory(AuditLogService.ACCESS_CONTROL_CATEGORY);
        var payment = new AuditLog();
        payment.setCategory(AuditLogService.PAYMENT_CATEGORY);
        var calls = new ArrayList<String>();
        var repository = (AuditLogRepository) Proxy.newProxyInstance(
                AuditLogRepository.class.getClassLoader(), new Class<?>[] {AuditLogRepository.class},
                (proxy, method, args) -> {
                    calls.add(method.getName());
                    if (method.getName().equals("findTop100ByCategoryOrderByOccurredAtDesc")) {
                        assertEquals(AuditLogService.ACCESS_CONTROL_CATEGORY, args[0]);
                        return List.of(access);
                    }
                    if (method.getName().equals("findTop100ByOrderByOccurredAtDesc")) {
                        return List.of(payment, access);
                    }
                    throw new AssertionError("Unexpected repository call: " + method.getName());
                });
        var service = new AuditLogService(repository, null);
        assertEquals(List.of(access), service.getLatestAccessControl());
        assertEquals(List.of(payment, access), service.getLatest());
        assertEquals(List.of("findTop100ByCategoryOrderByOccurredAtDesc", "findTop100ByOrderByOccurredAtDesc"), calls);
    }
}
