package tr.com.yavuzduran.push.dto;

/** @param publicKey VAPID application server key for {@code pushManager.subscribe} */
public record PushStatusResponse(String publicKey, int devices) {
}
