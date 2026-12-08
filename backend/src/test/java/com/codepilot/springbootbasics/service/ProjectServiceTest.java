
package com.codepilot.springbootbasics.service;

import com.codepilot.springbootbasics.dto.PageResponse;
import com.codepilot.springbootbasics.dto.ProjectCreateRequest;
import com.codepilot.springbootbasics.dto.ProjectResponse;
import com.codepilot.springbootbasics.entity.Project;
import com.codepilot.springbootbasics.entity.Workspace;
import com.codepilot.springbootbasics.exception.ResourceNotFoundException;
import com.codepilot.springbootbasics.repository.ProjectRepository;
import com.codepilot.springbootbasics.repository.WorkspaceRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private WorkspaceRepository workspaceRepository;

    @Mock
    private WorkspaceMemberService workspaceMemberService;

    @InjectMocks
    private ProjectService projectService;

    private Workspace workspace;

    @BeforeEach
    void setUp() throws Exception {

        workspace = new Workspace(
                "My Workspace",
                null
        );

        setGeneratedId(workspace, 10L);
    }

    private void setGeneratedId(Object entity, Long id)
            throws Exception {

        Field idField = entity.getClass().getDeclaredField("id");
        idField.setAccessible(true);
        idField.set(entity, id);
    }

    @Test
    void createProject_shouldCreateProject_whenUserIsManager() {

        String email = "test@example.com";
        Long workspaceId = 10L;

        ProjectCreateRequest request = new ProjectCreateRequest(
                "CodePilot API",
                "Backend development"
        );

        when(workspaceRepository.findById(workspaceId))
                .thenReturn(Optional.of(workspace));

        doReturn(mock(com.codepilot.springbootbasics.entity.WorkspaceMember.class))
                .when(workspaceMemberService)
                .requireManager(workspaceId, email);

        when(projectRepository.save(any(Project.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ProjectResponse response = projectService.createProject(
                workspaceId,
                request,
                email
        );

        assertNotNull(response);
        assertEquals("CodePilot API", response.name());
        assertEquals("Backend development", response.description());

        verify(workspaceRepository).findById(workspaceId);
        verify(workspaceMemberService).requireManager(workspaceId, email);
        verify(projectRepository).save(any(Project.class));
    }

    @Test
    void createProject_shouldThrowException_whenWorkspaceDoesNotExist() {

        Long workspaceId = 99L;

        ProjectCreateRequest request = new ProjectCreateRequest(
                "CodePilot API",
                "Backend development"
        );

        when(workspaceRepository.findById(workspaceId))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> projectService.createProject(
                        workspaceId,
                        request,
                        "test@example.com"
                )
        );

        verify(workspaceMemberService, never())
                .requireManager(anyLong(), anyString());

        verify(projectRepository, never())
                .save(any(Project.class));
    }

    @Test
    void getWorkspaceProjects_shouldReturnProjects_whenUserIsMember() {

        String email = "test@example.com";

        Project first = new Project(
                "Frontend",
                "User interface",
                workspace
        );

        Project second = new Project(
                "Backend",
                "REST API",
                workspace
        );

        when(workspaceRepository.findById(10L))
                .thenReturn(Optional.of(workspace));

        doReturn(mock(com.codepilot.springbootbasics.entity.WorkspaceMember.class))
                .when(workspaceMemberService)
                .requireMembership(10L, email);

        when(projectRepository.findByWorkspaceId(
                eq(10L),
                any(Pageable.class)
        )).thenReturn(new PageImpl<>(List.of(first, second)));

        PageResponse<ProjectResponse> response =
                projectService.getWorkspaceProjects(
                        10L,
                        email,
                        0,
                        10,
                        "id",
                        "asc"
                );

        assertNotNull(response);
        assertEquals(2, response.getContent().size());
        assertEquals("Frontend", response.getContent().get(0).name());
        assertEquals("Backend", response.getContent().get(1).name());
        assertEquals(2, response.getTotalElements());
        assertEquals(1, response.getTotalPages());
        assertTrue(response.isFirst());
        assertTrue(response.isLast());

        verify(workspaceMemberService)
                .requireMembership(10L, email);

        verify(projectRepository).findByWorkspaceId(
                eq(10L),
                any(Pageable.class)
        );
    }

    @Test
    void getWorkspaceProjects_shouldThrowException_whenWorkspaceDoesNotExist() {

        when(workspaceRepository.findById(99L))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> projectService.getWorkspaceProjects(
                        99L,
                        "test@example.com",
                        0,
                        10,
                        "id",
                        "asc"
                )
        );

        verify(workspaceMemberService, never())
                .requireMembership(anyLong(), anyString());

        verify(projectRepository, never()).findByWorkspaceId(
                anyLong(),
                any(Pageable.class)
        );
    }

    @Test
    void getProject_shouldReturnProject_whenUserIsMember() {

        String email = "test@example.com";
        Long projectId = 20L;

        Project project = new Project(
                "CodePilot API",
                "Backend development",
                workspace
        );

        when(projectRepository.findById(projectId))
                .thenReturn(Optional.of(project));

        doReturn(mock(com.codepilot.springbootbasics.entity.WorkspaceMember.class))
                .when(workspaceMemberService)
                .requireMembership(10L, email);

        ProjectResponse response =
                projectService.getProject(projectId, email);

        assertNotNull(response);
        assertEquals("CodePilot API", response.name());
        assertEquals("Backend development", response.description());

        verify(projectRepository).findById(projectId);
        verify(workspaceMemberService)
                .requireMembership(10L, email);
    }

    @Test
    void getProject_shouldThrowException_whenProjectDoesNotExist() {

        Long projectId = 99L;

        when(projectRepository.findById(projectId))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> projectService.getProject(
                        projectId,
                        "test@example.com"
                )
        );

        verify(workspaceMemberService, never())
                .requireMembership(anyLong(), anyString());
    }
}
