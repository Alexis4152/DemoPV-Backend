package com.boutique.pos.controller;

import com.boutique.pos.dto.ApiResponse;
import com.boutique.pos.dto.LoginThemeUpdate;
import com.boutique.pos.dto.LoginThemeView;
import com.boutique.pos.model.User;
import com.boutique.pos.service.LoginThemeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Activa o desactiva el tema de temporada del Login, bajo {@code /api/admin/login-theme}.
 * Exclusivo de SUPER_ADMIN: el Login es de plataforma, igual para todas las tiendas. El lado
 * público (lo que lee el Login) vive en {@code PublicLoginThemeController}.
 */
@RestController
@RequestMapping("/api/admin/login-theme")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AdminLoginThemeController {

    private final LoginThemeService loginThemeService;

    @GetMapping
    public ApiResponse<LoginThemeView> get() {
        return ApiResponse.ok(loginThemeService.get());
    }

    @PutMapping
    public ApiResponse<LoginThemeView> update(@Valid @RequestBody LoginThemeUpdate request,
                                              @AuthenticationPrincipal User actor) {
        LoginThemeView view = loginThemeService.update(request.getSeasonalEnabled(), actor);
        return ApiResponse.ok(view, view.isSeasonalEnabled()
                ? "Tema de temporada activado"
                : "Tema de temporada desactivado");
    }
}
