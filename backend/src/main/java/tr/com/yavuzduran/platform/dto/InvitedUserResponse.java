package tr.com.yavuzduran.platform.dto;

import tr.com.yavuzduran.user.dto.UserResponse;

/** @param temporaryPassword shown once; the user should change it after the first login */
public record InvitedUserResponse(UserResponse user, String temporaryPassword) {
}
