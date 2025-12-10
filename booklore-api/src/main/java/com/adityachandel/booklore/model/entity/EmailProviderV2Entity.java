package com.adityachandel.booklore.model.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "email_provider_v2", uniqueConstraints = {
        @UniqueConstraint(name = "uk_email_provider_v2_user_name", columnNames = {"user_id", "name"})
})
public class EmailProviderV2Entity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "host", nullable = false)
    private String host;

    @Column(name = "port", nullable = false)
    private int port;

    @Column(name = "username", nullable = false)
    private String username;

    @Column(name = "password", nullable = false)
    private String password;

    @Column(name = "from_address")
    private String fromAddress;

    @Column(name = "auth", nullable = false)
    private boolean auth;

    @Column(name = "start_tls", nullable = false)
    private boolean startTls;

    @Column(name = "is_default", nullable = false)
    private boolean defaultProvider;

    @Column(name = "shared", nullable = false)
    private boolean shared;
}

