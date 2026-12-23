package com.expensetracker.controller;

import com.expensetracker.dto.CategoryDto;
import com.expensetracker.dto.CreateCategoryRequest;
import com.expensetracker.dto.UpdateCategoryRequest;
import com.expensetracker.service.CategoryService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
class CategoryController {

	private final CategoryService categoryService;

	@PostMapping
	ResponseEntity<CategoryDto> create(@Valid @RequestBody CreateCategoryRequest request) {
		CategoryDto created = categoryService.create(request);
		return ResponseEntity.created(URI.create("/api/categories/" + created.id())).body(created);
	}

	@GetMapping
	List<CategoryDto> list() {
		return categoryService.list();
	}

	@GetMapping("/{id}")
	CategoryDto get(@PathVariable UUID id) {
		return categoryService.get(id);
	}

	@PutMapping("/{id}")
	CategoryDto update(@PathVariable UUID id, @Valid @RequestBody UpdateCategoryRequest request) {
		return categoryService.update(id, request);
	}

	@DeleteMapping("/{id}")
	ResponseEntity<Void> delete(@PathVariable UUID id) {
		categoryService.delete(id);
		return ResponseEntity.noContent().build();
	}

}
