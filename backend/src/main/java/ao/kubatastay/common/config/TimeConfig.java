package ao.kubatastay.common.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** "Today" is the date in Angola, wherever the server runs. */
@Configuration
public class TimeConfig {

	@Bean
	Clock clock() {
		return Clock.system(ZoneId.of("Africa/Luanda"));
	}

}
