package com.resolveit.resolveit_backend;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public String name;

    @Column(unique = true, nullable = false)
    public String email;

    @JsonIgnore
    public String password; // stored hashed, never sent to the browser

    public String role; // citizen, officer or admin

    public String department; // only for officers
}