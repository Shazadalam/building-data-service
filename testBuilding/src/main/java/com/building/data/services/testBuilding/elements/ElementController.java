package com.building.data.services.testBuilding.elements;

import java.util.List;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

@Controller
public class ElementController {

	private final ElementRepository repository;

	public ElementController(ElementRepository repository) {
		this.repository = repository;
	}

	@QueryMapping
	public List<Element> elements(@Argument Category category, @Argument String level) {
		return repository.findAll(category, level);
	}

	@QueryMapping
	public Element element(@Argument String id) {
		return repository.findById(id).orElse(null);
	}

	@SchemaMapping
	public Element host(Element element) {
		return element.hostId() == null ? null : repository.findById(element.hostId()).orElse(null);
	}

	@SchemaMapping
	public List<Element> walls(Element element) {
		return repository.findWalls(element.id());
	}

	@SchemaMapping
	public List<Element> rooms(Element element) {
		return repository.findRooms(element.id());
	}

	@SchemaMapping
	public List<Element> hosted(Element element) {
		return repository.findHosted(element.id());
	}

}
