package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

class AvatarServiceTest {
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 13, 'I', 'H', 'D', 'R'};

    private final CurrentUserService current = mock(CurrentUserService.class);
    private final UserRepository users = mock(UserRepository.class);
    private final CloudinaryStorageService storage = mock(CloudinaryStorageService.class);
    private final AvatarService service = new AvatarService(current, users, storage, "sdms/avatars");
    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId("u1");
        when(current.requireCurrentUser()).thenReturn(user);
    }

    @Test
    void recognisesImagesByContentNotByDeclaredType() {
        assertTrue(AvatarService.isSupportedImage(PNG));
        assertFalse(AvatarService.isSupportedImage("%PDF-1.4 fake image".getBytes()));
    }

    @Test
    void rejectsNonImageEvenWhenLabelledAsImage() {
        var fake = new MockMultipartFile("file", "a.png", "image/png", "%PDF-1.4 not really".getBytes());
        ApiException error = assertThrows(ApiException.class, () -> service.change(fake));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        verify(storage, never()).upload(any(), anyString(), anyString(), anyString());
    }

    @Test
    void rejectsFilesOverTwoMegabytes() {
        byte[] big = new byte[(int) AvatarService.MAX_BYTES + 1];
        System.arraycopy(PNG, 0, big, 0, PNG.length);
        assertThrows(ApiException.class, () -> service.change(new MockMultipartFile("file", "a.png", "image/png", big)));
    }

    @Test
    void changeStoresNewAvatarAndDeletesThePreviousOne() {
        user.setAvatarPublicId("sdms/avatars/old");
        when(storage.upload(any(), anyString(), eq("sdms/avatars"), eq("image")))
                .thenReturn(new CloudinaryStorageService.StoredFile("sdms/avatars/new", "https://cdn/new.png", "image"));

        var response = service.change(new MockMultipartFile("file", "a.png", "image/png", PNG));

        assertEquals("https://cdn/new.png", response.avatarUrl());
        assertEquals("sdms/avatars/new", user.getAvatarPublicId());
        verify(users).save(user);
        verify(storage).deleteQuietly("sdms/avatars/old", "image");
    }

    @Test
    void removeClearsAvatar() {
        user.setAvatarUrl("https://cdn/old.png");
        user.setAvatarPublicId("sdms/avatars/old");

        assertNull(service.remove().avatarUrl());
        assertNull(user.getAvatarUrl());
        verify(storage).deleteQuietly("sdms/avatars/old", "image");
    }
}
