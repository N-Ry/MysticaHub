package com.github.n_ry.backend.profile.dto;

import java.util.List;

public record ProfileRequest(String bio, String minecraftName, List<String> links, boolean emailPublic) {
}
