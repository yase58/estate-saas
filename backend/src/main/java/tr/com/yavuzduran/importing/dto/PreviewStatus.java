package tr.com.yavuzduran.importing.dto;

/**
 * NEW: will be created; EXISTS: the office already has this number (merge into it if the caller sees it);
 * DUPLICATE: the same number appeared earlier in this import; INVALID: no usable phone or name.
 */
public enum PreviewStatus {

	NEW, EXISTS, DUPLICATE, INVALID

}
