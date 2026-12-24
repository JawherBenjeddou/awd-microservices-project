package com.autoworld.profiles.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** A user of AutoWorld: a buyer or a seller in MS1, a customer elsewhere. */
@Entity
@Table(name = "user_profiles")
public class UserProfile {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@NotBlank
	@Column(nullable = false, length = 60)
	private String firstName;

	@NotBlank
	@Column(nullable = false, length = 60)
	private String lastName;

	@NotBlank
	@Email
	@Column(nullable = false, unique = true, length = 120)
	private String email;

	@Column(length = 30)
	private String phone;

	@Column(length = 60)
	private String city;

	public UserProfile() {
	}

	public UserProfile(String firstName, String lastName, String email, String phone, String city) {
		this.firstName = firstName;
		this.lastName = lastName;
		this.email = email;
		this.phone = phone;
		this.city = city;
	}

	public Long getId() { return id; }
	public void setId(Long id) { this.id = id; }
	public String getFirstName() { return firstName; }
	public void setFirstName(String firstName) { this.firstName = firstName; }
	public String getLastName() { return lastName; }
	public void setLastName(String lastName) { this.lastName = lastName; }
	public String getEmail() { return email; }
	public void setEmail(String email) { this.email = email; }
	public String getPhone() { return phone; }
	public void setPhone(String phone) { this.phone = phone; }
	public String getCity() { return city; }
	public void setCity(String city) { this.city = city; }
}
