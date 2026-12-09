package ao.kubatastay.notification;

/** Sends a text message. The provider is not chosen yet; see LoggingSmsSender. */
public interface SmsSender {

	void send(String phone, String message);

}
