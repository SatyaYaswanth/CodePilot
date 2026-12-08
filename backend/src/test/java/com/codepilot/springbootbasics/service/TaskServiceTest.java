
package com.codepilot.springbootbasics.service;

import com.codepilot.springbootbasics.dto.PageResponse;
import com.codepilot.springbootbasics.dto.TaskCreateRequest;
import com.codepilot.springbootbasics.dto.TaskResponse;
import com.codepilot.springbootbasics.entity.*;
import com.codepilot.springbootbasics.exception.ResourceNotFoundException;
import com.codepilot.springbootbasics.exception.UserNotFoundException;
import com.codepilot.springbootbasics.repository.CodePilotUserRepository;
import com.codepilot.springbootbasics.repository.ProjectRepository;
import com.codepilot.springbootbasics.repository.TaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

import java.lang.reflect.Field;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock
    private TaskRepository taskRepository;

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private WorkspaceMemberService workspaceMemberService;

    @Mock
    private CodePilotUserRepository codePilotUserRepository;

    @InjectMocks
    private TaskService taskService;

    private CodePilotUser user;
    private CodePilotUser assignee;
    private Workspace workspace;
    private Project project;

    private final String email = "test@example.com";
    private final Long workspaceId = 10L;
    private final Long projectId = 20L;

    @BeforeEach
    void setUp() throws Exception {

        user = new CodePilotUser(
                "Test User",
                email,
                "hashed-password",
                "USER"
        );

        setGeneratedId(user, 1L);

        assignee = new CodePilotUser(
                "Assignee",
                "assignee@example.com",
                "hashed-password",
                "USER"
        );

        setGeneratedId(assignee, 2L);

        workspace = new Workspace("Test Workspace", user);
        setGeneratedId(workspace, workspaceId);

        project = new Project(
                "CodePilot API",
                "Backend development",
                workspace
        );

        setGeneratedId(project, projectId);
    }

    private void setGeneratedId(Object entity, Long id)
            throws Exception {

        Field field = entity.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(entity, id);
    }

    private void authorizeProject() {

        when(projectRepository.findById(projectId))
                .thenReturn(Optional.of(project));
    }

    private Task createTask(
            String title,
            TaskStatus status,
            TaskPriority priority) {

        return new Task(
                title,
                "Task description",
                status,
                priority,
                project
        );
    }

    @Test
    void createTask_shouldCreateTask_whenManagerIsAuthorized() {

        authorizeProject();

        TaskCreateRequest request = new TaskCreateRequest(
                "Implement login",
                "Create JWT login endpoint",
                TaskStatus.IN_PROGRESS,
                TaskPriority.HIGH
        );

        when(taskRepository.save(any(Task.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TaskResponse response =
                taskService.createTask(projectId, request, email);

        assertNotNull(response);
        assertEquals("Implement login", response.title());
        assertEquals(TaskStatus.IN_PROGRESS, response.status());
        assertEquals(TaskPriority.HIGH, response.priority());

        verify(workspaceMemberService)
                .requireMembership(workspaceId, email);

        verify(workspaceMemberService)
                .requireManager(workspaceId, email);

        verify(taskRepository).save(any(Task.class));
    }

    @Test
    void createTask_shouldUseDefaults_whenStatusAndPriorityAreNull() {

        authorizeProject();

        TaskCreateRequest request = new TaskCreateRequest(
                "Write tests",
                "Add unit tests",
                null,
                null
        );

        when(taskRepository.save(any(Task.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TaskResponse response =
                taskService.createTask(projectId, request, email);

        assertEquals(TaskStatus.TODO, response.status());
        assertEquals(TaskPriority.MEDIUM, response.priority());
    }

    @Test
    void createTask_shouldFail_whenUserIsNotWorkspaceMember() {

        authorizeProject();

        doThrow(new AccessDeniedException("Not a workspace member"))
                .when(workspaceMemberService)
                .requireMembership(workspaceId, email);

        TaskCreateRequest request = new TaskCreateRequest(
                "Task",
                "Description",
                null,
                null
        );

        assertThrows(
                AccessDeniedException.class,
                () -> taskService.createTask(projectId, request, email)
        );

        verify(taskRepository, never()).save(any(Task.class));
    }

    @Test
    void createTask_shouldFail_whenUserIsNotManager() {

        authorizeProject();

        doThrow(new AccessDeniedException("Manager access required"))
                .when(workspaceMemberService)
                .requireManager(workspaceId, email);

        TaskCreateRequest request = new TaskCreateRequest(
                "Task",
                "Description",
                null,
                null
        );

        assertThrows(
                AccessDeniedException.class,
                () -> taskService.createTask(projectId, request, email)
        );

        verify(taskRepository, never()).save(any(Task.class));
    }

    @Test
    void createTask_shouldThrowException_whenProjectDoesNotExist() {

        when(projectRepository.findById(projectId))
                .thenReturn(Optional.empty());

        TaskCreateRequest request = new TaskCreateRequest(
                "Task",
                "Description",
                null,
                null
        );

        assertThrows(
                ResourceNotFoundException.class,
                () -> taskService.createTask(projectId, request, email)
        );

        verify(taskRepository, never()).save(any(Task.class));
    }

    @Test
    void getProjectTasks_shouldReturnTasks_whenMemberIsAuthorized() {

        authorizeProject();

        Task first = createTask(
                "Task One", TaskStatus.TODO, TaskPriority.MEDIUM);

        Task second = createTask(
                "Task Two", TaskStatus.COMPLETED, TaskPriority.HIGH);

        when(taskRepository.findByProjectWithFilters(
                eq(projectId),
                isNull(),
                isNull(),
                any(Pageable.class)
        )).thenReturn(new PageImpl<>(List.of(first, second)));

        PageResponse<TaskResponse> response =
                taskService.getProjectTasks(
                        projectId,
                        email,
                        0,
                        10,
                        "id",
                        "asc",
                        null,
                        null
                );

        assertEquals(2, response.getContent().size());
        assertEquals("Task One", response.getContent().get(0).title());
        assertEquals("Task Two", response.getContent().get(1).title());
        assertEquals(2, response.getTotalElements());
        assertEquals(1, response.getTotalPages());
        assertTrue(response.isFirst());
        assertTrue(response.isLast());

        verify(workspaceMemberService)
                .requireMembership(workspaceId, email);
    }

    @Test
    void getProjectTasks_shouldFail_whenUserIsNotMember() {

        authorizeProject();

        doThrow(new AccessDeniedException("Not a workspace member"))
                .when(workspaceMemberService)
                .requireMembership(workspaceId, email);

        assertThrows(
                AccessDeniedException.class,
                () -> taskService.getProjectTasks(
                        projectId, email, 0, 10,
                        "id", "asc", null, null
                )
        );

        verify(taskRepository, never()).findByProjectWithFilters(
                anyLong(), any(), any(), any(Pageable.class)
        );
    }

    @Test
    void getTask_shouldReturnTask_whenTaskBelongsToProject() {

        authorizeProject();

        Task task = createTask(
                "Implement login",
                TaskStatus.IN_PROGRESS,
                TaskPriority.HIGH
        );

        when(taskRepository.findByIdAndProject_Id(30L, projectId))
                .thenReturn(Optional.of(task));

        TaskResponse response =
                taskService.getTask(projectId, 30L, email);

        assertEquals("Implement login", response.title());
        assertEquals(TaskStatus.IN_PROGRESS, response.status());
    }

    @Test
    void getTask_shouldThrowException_whenTaskDoesNotExist() {

        authorizeProject();

        when(taskRepository.findByIdAndProject_Id(99L, projectId))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> taskService.getTask(projectId, 99L, email)
        );
    }

    @Test
    void updateTask_shouldUpdateTask_whenManagerIsAuthorized() {

        authorizeProject();

        Task task = createTask(
                "Old title", TaskStatus.TODO, TaskPriority.LOW);

        TaskCreateRequest request = new TaskCreateRequest(
                "Updated title",
                "Updated description",
                TaskStatus.COMPLETED,
                TaskPriority.HIGH
        );

        when(taskRepository.findByIdAndProject_Id(30L, projectId))
                .thenReturn(Optional.of(task));

        when(taskRepository.save(task)).thenReturn(task);

        TaskResponse response =
                taskService.updateTask(projectId, 30L, request, email);

        assertEquals("Updated title", response.title());
        assertEquals("Updated description", response.description());
        assertEquals(TaskStatus.TODO, response.status());
        assertEquals(TaskPriority.HIGH, response.priority());

        verify(workspaceMemberService)
                .requireManager(workspaceId, email);

        verify(taskRepository).save(task);
    }

    @Test
    void updateTask_shouldFail_whenUserIsNotManager() {

        authorizeProject();

        doThrow(new AccessDeniedException("Manager access required"))
                .when(workspaceMemberService)
                .requireManager(workspaceId, email);

        TaskCreateRequest request = new TaskCreateRequest(
                "Updated title",
                "Updated description",
                null,
                TaskPriority.HIGH
        );

        assertThrows(
                AccessDeniedException.class,
                () -> taskService.updateTask(
                        projectId, 30L, request, email)
        );

        verify(taskRepository, never()).save(any(Task.class));
    }

    @Test
    void assignTask_shouldAssignWorkspaceMember() {

        authorizeProject();

        Task task = createTask(
                "Assign task", TaskStatus.TODO, TaskPriority.MEDIUM);

        when(taskRepository.findByIdAndProject_Id(30L, projectId))
                .thenReturn(Optional.of(task));

        when(codePilotUserRepository.findById(2L))
                .thenReturn(Optional.of(assignee));

        when(taskRepository.save(task)).thenReturn(task);

        TaskResponse response =
                taskService.assignTask(projectId, 30L, 2L, email);

        assertNotNull(response);
        assertEquals(assignee, task.getAssignee());

        verify(workspaceMemberService)
                .requireManager(workspaceId, email);

        verify(workspaceMemberService)
                .requireMembership(workspaceId, assignee.getEmail());
    }

    @Test
    void assignTask_shouldClearAssignment_whenAssigneeIdIsNull() {

        authorizeProject();

        Task task = createTask(
                "Remove assignment", TaskStatus.TODO, TaskPriority.MEDIUM);

        task.setAssignee(assignee);

        when(taskRepository.findByIdAndProject_Id(30L, projectId))
                .thenReturn(Optional.of(task));

        when(taskRepository.save(task)).thenReturn(task);

        taskService.assignTask(projectId, 30L, null, email);

        assertNull(task.getAssignee());
        verify(taskRepository).save(task);
    }

    @Test
    void assignTask_shouldThrowException_whenAssigneeDoesNotExist() {

        authorizeProject();

        Task task = createTask(
                "Assign task", TaskStatus.TODO, TaskPriority.MEDIUM);

        when(taskRepository.findByIdAndProject_Id(30L, projectId))
                .thenReturn(Optional.of(task));

        when(codePilotUserRepository.findById(99L))
                .thenReturn(Optional.empty());

        assertThrows(
                UserNotFoundException.class,
                () -> taskService.assignTask(projectId, 30L, 99L, email)
        );

        verify(taskRepository, never()).save(any(Task.class));
    }

    @Test
    void updateTaskDueDate_shouldUpdateDeadline() {

        authorizeProject();

        Task task = createTask(
                "Deadline task", TaskStatus.TODO, TaskPriority.MEDIUM);

        LocalDate dueDate = LocalDate.of(2027, 1, 15);

        when(taskRepository.findByIdAndProject_Id(30L, projectId))
                .thenReturn(Optional.of(task));

        when(taskRepository.save(task)).thenReturn(task);

        taskService.updateTaskDueDate(
                projectId, 30L, dueDate, email);

        assertEquals(dueDate, task.getDueDate());

        verify(workspaceMemberService)
                .requireManager(workspaceId, email);
    }

    @Test
    void updateTaskDueDate_shouldClearDeadline_whenDateIsNull() {

        authorizeProject();

        Task task = createTask(
                "Deadline task", TaskStatus.TODO, TaskPriority.MEDIUM);

        task.setDueDate(LocalDate.of(2027, 1, 15));

        when(taskRepository.findByIdAndProject_Id(30L, projectId))
                .thenReturn(Optional.of(task));

        when(taskRepository.save(task)).thenReturn(task);

        taskService.updateTaskDueDate(projectId, 30L, null, email);

        assertNull(task.getDueDate());
    }

    @Test
    void updateTaskStatus_shouldMoveTodoToInProgress() {

        authorizeProject();

        Task task = createTask(
                "Status task", TaskStatus.TODO, TaskPriority.MEDIUM);

        when(taskRepository.findByIdAndProject_Id(30L, projectId))
                .thenReturn(Optional.of(task));

        when(taskRepository.save(task)).thenReturn(task);

        TaskResponse response = taskService.updateTaskStatus(
                projectId, 30L, TaskStatus.IN_PROGRESS, email);

        assertEquals(TaskStatus.IN_PROGRESS, response.status());
        verify(taskRepository).save(task);
    }

    @Test
    void updateTaskStatus_shouldRejectInvalidTransition() {

        authorizeProject();

        Task task = createTask(
                "Status task", TaskStatus.TODO, TaskPriority.MEDIUM);

        when(taskRepository.findByIdAndProject_Id(30L, projectId))
                .thenReturn(Optional.of(task));

        assertThrows(
                IllegalArgumentException.class,
                () -> taskService.updateTaskStatus(
                        projectId, 30L, TaskStatus.COMPLETED, email)
        );

        verify(taskRepository, never()).save(any(Task.class));
    }

    @Test
    void updateTaskStatus_shouldRejectNullStatus() {

        authorizeProject();

        Task task = createTask(
                "Status task", TaskStatus.TODO, TaskPriority.MEDIUM);

        when(taskRepository.findByIdAndProject_Id(30L, projectId))
                .thenReturn(Optional.of(task));

        assertThrows(
                IllegalArgumentException.class,
                () -> taskService.updateTaskStatus(
                        projectId, 30L, null, email)
        );

        verify(taskRepository, never()).save(any(Task.class));
    }

    @Test
    void deleteTask_shouldDeleteTask_whenManagerIsAuthorized() {

        authorizeProject();

        Task task = createTask(
                "Task to delete", TaskStatus.TODO, TaskPriority.MEDIUM);

        when(taskRepository.findByIdAndProject_Id(30L, projectId))
                .thenReturn(Optional.of(task));

        taskService.deleteTask(projectId, 30L, email);

        verify(workspaceMemberService)
                .requireManager(workspaceId, email);

        verify(taskRepository).delete(task);
    }

    @Test
    void deleteTask_shouldThrowException_whenTaskDoesNotExist() {

        authorizeProject();

        when(taskRepository.findByIdAndProject_Id(99L, projectId))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> taskService.deleteTask(projectId, 99L, email)
        );

        verify(taskRepository, never()).delete(any(Task.class));
    }
}
