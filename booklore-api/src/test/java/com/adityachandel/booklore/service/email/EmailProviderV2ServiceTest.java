package com.adityachandel.booklore.service.email;

import com.adityachandel.booklore.config.security.service.AuthenticationService;
import com.adityachandel.booklore.model.dto.BookLoreUser;
import com.adityachandel.booklore.model.entity.EmailProviderV2Entity;
import com.adityachandel.booklore.model.entity.UserEmailProviderPreferenceEntity;
import com.adityachandel.booklore.repository.EmailProviderV2Repository;
import com.adityachandel.booklore.repository.UserEmailProviderPreferenceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailProviderV2ServiceTest {

    @Mock
    private EmailProviderV2Repository repository;

    @Mock
    private UserEmailProviderPreferenceRepository preferenceRepository;

    @Mock
    private AuthenticationService authService;

    @InjectMocks
    private EmailProviderV2Service service;

    private BookLoreUser user;

    @BeforeEach
    void setUp() {
        user = mock(BookLoreUser.class);
        when(user.getId()).thenReturn(7L);
        when(authService.getAuthenticatedUser()).thenReturn(user);
    }

    @Test
    void deleteEmailProvider_updatesDefaultOnlyForOwner() {
        EmailProviderV2Entity toDelete = EmailProviderV2Entity.builder()
                .id(11L)
                .userId(7L)
                .name("DeleteMe")
                .build();

        EmailProviderV2Entity keep = EmailProviderV2Entity.builder()
                .id(12L)
                .userId(7L)
                .name("Keep")
                .build();

        UserEmailProviderPreferenceEntity preference = UserEmailProviderPreferenceEntity.builder()
                .id(5L)
                .userId(7L)
                .defaultProviderId(11L)
                .build();

        when(repository.findByIdAndUserId(11L, 7L)).thenReturn(Optional.of(toDelete));
        when(preferenceRepository.findByUserId(7L)).thenReturn(Optional.of(preference));
        when(repository.findAllByUserId(7L)).thenReturn(List.of(toDelete, keep));

        service.deleteEmailProvider(11L);

        verify(preferenceRepository).save(preference);
        verify(preferenceRepository, never()).findAll();
        verify(preferenceRepository, never()).delete(any());
        verify(repository).deleteById(11L);
        assertThat(preference.getDefaultProviderId()).isEqualTo(12L);
    }

    @Test
    void deleteEmailProvider_clearsPreferenceWhenNoAlternatives() {
        EmailProviderV2Entity toDelete = EmailProviderV2Entity.builder()
                .id(21L)
                .userId(7L)
                .name("Solo")
                .build();

        UserEmailProviderPreferenceEntity preference = UserEmailProviderPreferenceEntity.builder()
                .id(6L)
                .userId(7L)
                .defaultProviderId(21L)
                .build();

        when(repository.findByIdAndUserId(21L, 7L)).thenReturn(Optional.of(toDelete));
        when(preferenceRepository.findByUserId(7L)).thenReturn(Optional.of(preference));
        when(repository.findAllByUserId(7L)).thenReturn(List.of(toDelete));

        service.deleteEmailProvider(21L);

        verify(preferenceRepository).deleteByUserId(7L);
        verify(preferenceRepository, never()).save(any());
        verify(repository).deleteById(21L);
    }
}
