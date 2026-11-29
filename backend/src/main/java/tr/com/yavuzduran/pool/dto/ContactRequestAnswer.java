package tr.com.yavuzduran.pool.dto;

import jakarta.validation.constraints.Size;

public record ContactRequestAnswer(boolean accept, @Size(max = 1000) String note) {
}
