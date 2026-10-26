package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.Attachment;
import fit.se.smartdormitorymanagementsystemserver.repository.AttachmentRepository;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class AttachmentServiceTests {
    private final AttachmentRepository repository=mock(AttachmentRepository.class);
    private final CurrentUserService user=mock(CurrentUserService.class);
    private final CloudinaryStorageService storage=mock(CloudinaryStorageService.class);
    private final AttachmentService service=new AttachmentService(EntityReferenceFixtures.resolver(), repository,user,storage,"attachments");
    @BeforeEach void setup() {
        when(user.getCurrentUserId()).thenReturn("user-1");
        when(storage.upload(any(),anyString(),anyString(),anyString())).thenAnswer(invocation ->
            new CloudinaryStorageService.StoredFile(invocation.getArgument(1),"https://example.test/file",invocation.getArgument(3)));
        when(repository.saveAllAndFlush(any())).thenAnswer(invocation -> {
            var values=new ArrayList<Attachment>();
            ((Iterable<Attachment>)invocation.getArgument(0)).forEach(values::add);
            values.forEach(item->item.setId(item.getOriginalName()));
            return values;
        });
    }
    @Test void rejectsWholeBatchBeforeUploadingWhenOneMimeIsInvalid() {
        assertThrows(ApiException.class,()->service.uploadBatch(List.of(file("ok.jpg","image/jpeg"),file("bad.exe","application/octet-stream"))));
        verifyNoInteractions(storage,repository);
    }
    @Test void uploadsConcurrentlyAndReturnsOriginalOrderAndSanitizedNames() {
        var started=new CountDownLatch(2);
        when(storage.upload(any(),anyString(),anyString(),anyString())).thenAnswer(invocation -> {
            started.countDown(); assertTrue(started.await(5,TimeUnit.SECONDS));
            return new CloudinaryStorageService.StoredFile(invocation.getArgument(1),"url",invocation.getArgument(3));
        });
        var result=service.uploadBatch(List.of(file("C:\\temp\\a.jpg","image/jpeg"),file("b.pdf","application/pdf")));
        assertEquals(List.of("a.jpg","b.pdf"),result.stream().map(item->item.name()).toList());
        verify(repository).saveAllAndFlush(any());
    }
    @Test void cleansSuccessfulUploadsWhenAnyWorkerFails() {
        when(storage.upload(any(),anyString(),anyString(),eq("raw"))).thenThrow(new IllegalStateException("storage down"));
        assertThrows(IllegalStateException.class,()->service.uploadBatch(List.of(file("a.jpg","image/jpeg"),file("b.pdf","application/pdf"))));
        verify(storage).deleteQuietly(anyString(),eq("image")); verifyNoInteractions(repository);
    }
    @Test void cleansCloudFilesWhenDatabaseFlushFails() {
        doThrow(new IllegalStateException("database down")).when(repository).saveAllAndFlush(any());
        assertThrows(IllegalStateException.class,()->service.uploadBatch(List.of(file("a.jpg","image/jpeg"))));
        verify(storage).deleteQuietly(anyString(),eq("image"));
    }
    @Test void cleansFilesOnCommitFailure() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.uploadBatch(List.of(file("a.jpg","image/jpeg")));
            var synchronization=TransactionSynchronizationManager.getSynchronizations().getFirst();
            synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            verify(storage).deleteQuietly(anyString(),eq("image"));
        } finally { TransactionSynchronizationManager.clearSynchronization(); }
    }
    @Test void retainsCloudFilesAfterSuccessfulCommit() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.uploadBatch(List.of(file("a.jpg","image/jpeg")));
            TransactionSynchronizationManager.getSynchronizations().getFirst().afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
            verify(storage,never()).deleteQuietly(anyString(),anyString());
        } finally { TransactionSynchronizationManager.clearSynchronization(); }
    }
    @Test void rejectsTooManyFilesBeforeStorage() {
        assertThrows(ApiException.class,()->service.uploadBatch(java.util.Collections.nCopies(11,file("a.jpg","image/jpeg"))));
        verifyNoInteractions(storage,repository);
    }
    private MockMultipartFile file(String name,String type) { return new MockMultipartFile("files",name,type,new byte[]{1,2,3}); }
}
