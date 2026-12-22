package com.github.n_ry.backend.minecraft_server.controller;

import com.github.n_ry.backend.minecraft_server.dto.PluginCatalog;
import com.github.n_ry.backend.minecraft_server.service.PluginCatalogService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

/** 探すのは Moderator 以上、入れるのは Admin のみ（SecurityConfig で制限） */
@RestController
@RequestMapping("/api/server/plugins/catalog")
public class PluginCatalogController {
    private final PluginCatalogService catalogService;

    public PluginCatalogController(PluginCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/search")
    public PluginCatalog.SearchResult search(@RequestParam(defaultValue = "") String query,
                                             @RequestParam(defaultValue = "0") int page) throws IOException {
        return catalogService.search(query, page);
    }

    @GetMapping("/projects/{projectId}/versions")
    public List<PluginCatalog.Version> versions(@PathVariable String projectId) throws IOException {
        return catalogService.versions(projectId);
    }

    @GetMapping("/versions/{versionId}/plan")
    public PluginCatalog.InstallPlan plan(@PathVariable String versionId) throws IOException {
        return catalogService.plan(versionId);
    }

    /** 押したときだけ呼ばれる。jar が変わらなければ、しばらくは前の結果を返す */
    @GetMapping("/updates")
    public PluginCatalog.UpdateCheck updates() throws IOException {
        return catalogService.updates();
    }

    @PostMapping("/install")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void install(@RequestBody PluginCatalog.InstallRequest request) throws IOException {
        catalogService.install(request.versionIds());
    }
}
