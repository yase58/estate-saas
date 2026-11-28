package tr.com.yavuzduran.matching.dto;

import jakarta.validation.constraints.NotNull;

import tr.com.yavuzduran.matching.MatchStatus;

public record MatchStatusRequest(@NotNull MatchStatus status) {
}
