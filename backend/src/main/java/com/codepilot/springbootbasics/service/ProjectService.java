
package com.codepilot.springbootbasics.service;

import com.codepilot.springbootbasics.dto.ProjectCreateRequest;
import com.codepilot.springbootbasics.dto.ProjectResponse;
import com.codepilot.springbootbasics.entity.Project;
import com.codepilot.springbootbasics.entity.Workspace;
import com.codepilot.springbootbasics.repository.ProjectRepository;
import com.codepilot.springbootbasics.repository.WorkspaceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import com.codepilot.springbootbasics.exception.ResourceNotFoundException;
import com.codepilot.springbootbasics.dto.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberService workspaceMemberService;


    public ProjectService(
            ProjectRepository projectRepository,
            WorkspaceRepository workspaceRepository,
            WorkspaceMemberService workspaceMemberService) {

        this.projectRepository = projectRepository;
        this.workspaceRepository = workspaceRepository;
        this.workspaceMemberService = workspaceMemberService;
    }

    @Transactional
    public ProjectResponse createProject(
            Long workspaceId,
            ProjectCreateRequest request,
            String authenticatedEmail) {

        Workspace workspace = workspaceRepository
                .findById(workspaceId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Workspace not found with id: " + workspaceId));

        workspaceMemberService.requireManager(
                workspaceId, authenticatedEmail);

        Project project = new Project(
                request.name(),
                request.description(),
                workspace
        );

        Project savedProject = projectRepository.save(project);

        return ProjectResponse.from(savedProject);
    }


    @Transactional(readOnly = true)
    public PageResponse<ProjectResponse> getWorkspaceProjects(
            Long workspaceId,
            String authenticatedEmail,
            int page,
            int size,
            String sortBy,
            String direction) {


        Workspace workspace = workspaceRepository
                .findById(workspaceId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Workspace not found with id: " + workspaceId));

        workspaceMemberService.requireMembership(
                workspaceId, authenticatedEmail);

        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException(
                    "Page must be non-negative and size must be between 1 and 100");
        }

        if (!List.of("id", "name", "description").contains(sortBy)) {
            throw new IllegalArgumentException("Invalid project sort field");
        }

        Sort.Direction sortDirection;
        try {
            sortDirection = Sort.Direction.fromString(direction);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    "Direction must be 'asc' or 'desc'");
        }

        Pageable pageable = PageRequest.of(
                page, size, Sort.by(sortDirection, sortBy));

        return PageResponse.from(
                projectRepository
                        .findByWorkspaceId(workspace.getId(), pageable)
                        .map(ProjectResponse::from)
        );
    }


    @Transactional(readOnly = true)
    public ProjectResponse getProject(
            Long projectId,
            String authenticatedEmail) {

        Project project = projectRepository
                .findById(projectId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Project not found with id: " + projectId));

        workspaceMemberService.requireMembership(
                project.getWorkspace().getId(),
                authenticatedEmail);

        return ProjectResponse.from(project);
    }
}
