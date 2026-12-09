package ao.kubatastay.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Development stand-in until an SMS provider is picked: writes the message to
 * the log instead of sending it. Any other SmsSender bean replaces it.
 */
@Configuration
class SmsConfig {

	@Bean
	@ConditionalOnMissingBean(SmsSender.class)
	SmsSender loggingSmsSender() {
		return new LoggingSmsSender();
	}

	static class LoggingSmsSender implements SmsSender {

		private static final Logger log = LoggerFactory.getLogger(LoggingSmsSender.class);

		@Override
		public void send(String phone, String message) {
			log.warn("SMS not sent (no provider configured) to {}: {}", phone, message);
		}

	}

}
