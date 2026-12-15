package com.assistant.controller;

import com.assistant.model.dto.workspace.AddMemberRequest;
import com.assistant.model.dto.workspace.CreateWorkspaceRequest;
import com.assistant.model.dto.workspace.MemberResponse;
import com.assistant.model.dto.workspace.WorkspaceResponse;
import com.assistant.security.CurrentUserId;
import com.assistant.service.WorkspaceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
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
    public WorkspaceResponse create(@CurrentUserId UUID userId,
                                    @Valid @RequestBody CreateWorkspaceRequest request) {
        return workspaceService.create(userId, request);
    }

    @GetMapping
    @Operation(summary = "List the workspaces I belong to, with my role in each")
    public List<WorkspaceResponse> listMine(@CurrentUserId UUID userId) {
        return workspaceService.listMine(userId);
    }

    @GetMapping("/{id}/members")
    @Operation(summary = "List a workspace's members")
    public List<MemberResponse> listMembers(@CurrentUserId UUID userId, @PathVariable UUID id) {
        return workspaceService.listMembers(userId, id);
    }

    @PostMapping("/{id}/members")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a registered user to the workspace (admins only)")
    public MemberResponse addMember(@CurrentUserId UUID userId, @PathVariable UUID id,
                                    @Valid @RequestBody AddMemberRequest request) {
        return workspaceService.addMember(userId, id, request);
    }
}
