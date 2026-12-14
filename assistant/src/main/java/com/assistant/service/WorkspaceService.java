package com.assistant.service;

import com.assistant.common.enums.Role;
import com.assistant.exception.ApiException;
import com.assistant.exception.ErrorCode;
import com.assistant.model.Membership;
import com.assistant.model.User;
import com.assistant.model.Workspace;
import com.assistant.model.dto.workspace.AddMemberRequest;
import com.assistant.model.dto.workspace.CreateWorkspaceRequest;
import com.assistant.model.dto.workspace.MemberResponse;
import com.assistant.model.dto.workspace.WorkspaceResponse;
import com.assistant.repository.MembershipRepository;
import com.assistant.repository.UserRepository;
import com.assistant.repository.WorkspaceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WorkspaceService {

    private final WorkspaceRepository workspaceRepository;
    private final MembershipRepository membershipRepository;
    private final UserRepository userRepository;

    /** Creates a workspace; the creator becomes its first admin. */
    @Transactional
    public WorkspaceResponse create(UUID userId, CreateWorkspaceRequest request) {
        User user = userRepository.getReferenceById(userId);
        Workspace workspace = new Workspace();
        workspace.setName(request.getName().trim());
        workspaceRepository.save(workspace);
        Membership membership = membershipRepository.saveAndFlush(new Membership(user, workspace, Role.ADMIN));
        return WorkspaceResponse.from(membership);
    }

    @Transactional(readOnly = true)
    public List<WorkspaceResponse> listMine(UUID userId) {
        return membershipRepository.findByUserIdOrderByCreatedAtAsc(userId).stream()
                .map(WorkspaceResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MemberResponse> listMembers(UUID userId, UUID workspaceId) {
        requireMember(userId, workspaceId);
        return membershipRepository.findByWorkspaceIdOrderByCreatedAtAsc(workspaceId).stream()
                .map(MemberResponse::from)
                .toList();
    }

    @Transactional
    public MemberResponse addMember(UUID adminId, UUID workspaceId, AddMemberRequest request) {
        Membership admin = requireAdmin(adminId, workspaceId);
        User newMember = userRepository.findByEmail(AuthService.normalizeEmail(request.getEmail()))
                .orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));
        if (membershipRepository.existsByUserIdAndWorkspaceId(newMember.getId(), workspaceId)) {
            throw new ApiException(ErrorCode.ALREADY_A_MEMBER);
        }
        Role role = request.getRole() != null ? request.getRole() : Role.MEMBER;
        Membership membership = membershipRepository.saveAndFlush(
                new Membership(newMember, admin.getWorkspace(), role));
        return MemberResponse.from(membership);
    }

    /**
     * The caller's membership, or 404 if they are not in the workspace. A non-member gets the
     * same answer as for a workspace that doesn't exist, so workspace IDs can't be probed.
     */
    public Membership requireMember(UUID userId, UUID workspaceId) {
        return membershipRepository.findByUserIdAndWorkspaceId(userId, workspaceId)
                .orElseThrow(() -> new ApiException(ErrorCode.WORKSPACE_NOT_FOUND));
    }

    /** As {@link #requireMember}, and 403 if the caller is a member but not an admin. */
    public Membership requireAdmin(UUID userId, UUID workspaceId) {
        Membership membership = requireMember(userId, workspaceId);
        if (membership.getRole() != Role.ADMIN) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Only workspace admins can do this");
        }
        return membership;
    }
}
