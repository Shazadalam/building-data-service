package com.building.data.services.testBuilding;

import org.springframework.boot.info.BuildProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class VersionController {

	private final BuildProperties buildProperties;

	public VersionController(BuildProperties buildProperties) {
		this.buildProperties = buildProperties;
	}

	@GetMapping("/version")
	public VersionInfo version() {
		return new VersionInfo(buildProperties.getName(), buildProperties.getVersion());
	}

	public record VersionInfo(String name, String version) {
	}

}
