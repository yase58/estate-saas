package tr.com.yavuzduran.inquiry;

import java.util.UUID;

/** Published inside the transaction after an inquiry was created or changed (matching recalculates). */
public record InquirySaved(UUID inquiryId) {
}
