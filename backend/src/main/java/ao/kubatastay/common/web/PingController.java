package ao.kubatastay.common.web;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lets the frontend check that the API is reachable. */
@RestController
@RequestMapping("/api/v1/public")
class PingController {

	@GetMapping("/ping")
	Map<String, String> ping() {
		return Map.of("status", "ok", "service", "kubatastay");
	}

}
