package com.adityachandel.booklore.service.email;

import com.adityachandel.booklore.config.security.service.AuthenticationService;
import com.adityachandel.booklore.model.dto.BookLoreUser;
import com.adityachandel.booklore.model.dto.EmailRecipientV2;
import com.adityachandel.booklore.model.dto.request.CreateEmailRecipientRequest;
import com.adityachandel.booklore.model.entity.EmailRecipientV2Entity;
import com.adityachandel.booklore.repository.EmailRecipientV2Repository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailRecipientV2ServiceTest {

    @Mock
    private EmailRecipientV2Repository repository;

    @Mock
    private com.adityachandel.booklore.mapper.EmailRecipientV2Mapper mapper;

    @Mock
    private AuthenticationService authService;

    @InjectMocks
    private EmailRecipientV2Service service;

    private BookLoreUser user;

    @BeforeEach
    void setUp() {
        user = mock(BookLoreUser.class);
        when(user.getId()).thenReturn(99L);
        when(authService.getAuthenticatedUser()).thenReturn(user);
    }

    @Test
    void createEmailRecipient_scopesDefaultWithinUser() {
        CreateEmailRecipientRequest request = CreateEmailRecipientRequest.builder()
                .email("reader@example.com")
                .name("Reader")
                .defaultRecipient(true)
                .build();

        EmailRecipientV2Entity entity = new EmailRecipientV2Entity();
        EmailRecipientV2 dto = EmailRecipientV2.builder().id(1L).userId(99L).email("reader@example.com").name("Reader").defaultRecipient(true).build();

        when(repository.countByUserId(99L)).thenReturn(0L);
        when(mapper.toEntity(request)).thenReturn(entity);
        when(repository.save(entity)).thenReturn(entity);
        when(mapper.toDTO(entity)).thenReturn(dto);

        EmailRecipientV2 result = service.createEmailRecipient(request);

        assertThat(result).isEqualTo(dto);
        verify(repository).updateAllRecipientsToNonDefault(99L);
        verify(repository).save(entity);
        verify(repository, never()).count();
        assertThat(entity.getUserId()).isEqualTo(99L);
        assertThat(entity.isDefaultRecipient()).isTrue();
    }

    @Test
    void deleteEmailRecipient_reassignsDefaultOnlyWithinUser() {
        EmailRecipientV2Entity toDelete = EmailRecipientV2Entity.builder()
                .id(5L)
                .userId(99L)
                .defaultRecipient(true)
                .email("old@example.com")
                .name("Old")
                .build();

        EmailRecipientV2Entity replacement = EmailRecipientV2Entity.builder()
                .id(6L)
                .userId(99L)
                .defaultRecipient(false)
                .email("new@example.com")
                .name("New")
                .build();

        when(repository.findByIdAndUserId(5L, 99L)).thenReturn(java.util.Optional.of(toDelete));
        when(repository.findAllByUserId(99L)).thenReturn(List.of(replacement));

        service.deleteEmailRecipient(5L);

        verify(repository).deleteById(5L);
        verify(repository).findAllByUserId(99L);
        verify(repository).updateAllRecipientsToNonDefault(99L);
        verify(repository).save(replacement);
        verify(repository, never()).findAll();
        assertThat(replacement.isDefaultRecipient()).isTrue();
    }
}
