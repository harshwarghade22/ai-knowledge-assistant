package com.assistant.controller;

import com.assistant.model.dto.workspace.AddMemberRequest;
import com.assistant.model.dto.workspace.CreateWorkspaceRequest;
import com.assistant.model.dto.workspace.MemberResponse;
import com.assistant.model.dto.workspace.WorkspaceResponse;
import com.assistant.security.CurrentUser;
import com.assistant.service.WorkspaceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/workspaces")
@RequiredArgsConstructor
@Tag(name = "Workspaces")
public class WorkspaceController {

    private final WorkspaceService workspaceService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a workspace; the creator becomes its admin")
    public WorkspaceResponse create(@AuthenticationPrincipal Jwt jwt,
                                    @Valid @RequestBody CreateWorkspaceRequest request) {
        return workspaceService.create(CurrentUser.id(jwt), request);
    }

    @GetMapping
    @Operation(summary = "List the workspaces I belong to, with my role in each")
    public List<WorkspaceResponse> listMine(@AuthenticationPrincipal Jwt jwt) {
        return workspaceService.listMine(CurrentUser.id(jwt));
    }

    @GetMapping("/{id}/members")
    @Operation(summary = "List a workspace's members")
    public List<MemberResponse> listMembers(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return workspaceService.listMembers(CurrentUser.id(jwt), id);
    }

    @PostMapping("/{id}/members")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a registered user to the workspace (admins only)")
    public MemberResponse addMember(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                    @Valid @RequestBody AddMemberRequest request) {
        return workspaceService.addMember(CurrentUser.id(jwt), id, request);
    }
}
