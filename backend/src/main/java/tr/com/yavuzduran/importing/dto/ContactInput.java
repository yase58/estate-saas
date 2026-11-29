package tr.com.yavuzduran.importing.dto;

import jakarta.validation.constraints.Size;

/** A contact picked from the phone's address book (Contact Picker API). */
public record ContactInput(@Size(max = 200) String name, @Size(max = 40) String phone, @Size(max = 254) String email) {
}
