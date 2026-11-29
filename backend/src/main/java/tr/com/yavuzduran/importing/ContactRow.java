package tr.com.yavuzduran.importing;

/** One contact read from a file or the phone's address book (values as found, not yet normalised). */
public record ContactRow(String name, String phone, String email) {
}
