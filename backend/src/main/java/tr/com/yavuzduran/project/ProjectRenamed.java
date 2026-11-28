package tr.com.yavuzduran.project;

/** Published inside the renaming transaction; customers tagged with the old name follow the new one. */
public record ProjectRenamed(String oldName, String newName) {
}
