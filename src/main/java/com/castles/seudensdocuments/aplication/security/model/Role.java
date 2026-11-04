package com.castles.seudensdocuments.aplication.security.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "role")
@AllArgsConstructor
@NoArgsConstructor
@Builder
@EqualsAndHashCode(of = "name")
@Getter
@Setter
public class Role {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "role_generator")
    @SequenceGenerator(name = "role_generator", sequenceName = "role_sequence", allocationSize = 50)
    private Long id;

    @Column(nullable = false, unique = false, length = 50)
    private String name;

}
