package com.aastha.banking.health;

import java.util.Map;

import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class HealthController {

	/**
	 * Public liveness probe. CORS is open so the desktop shell's splash screen can poll it
	 * before the hosted console is loaded.
	 */
	@CrossOrigin(origins = "*")
	@GetMapping("/health")
	public Map<String, String> health() {
		return Map.of("status", "ok");
	}

}
