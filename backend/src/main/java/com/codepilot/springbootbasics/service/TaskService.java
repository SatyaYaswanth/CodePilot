
package com.codepilot.springbootbasics.service;

import com.codepilot.springbootbasics.dto.TaskCreateRequest;
import com.codepilot.springbootbasics.dto.TaskResponse;
import com.codepilot.springbootbasics.entity.CodePilotUser;
import com.codepilot.springbootbasics.entity.Project;
import com.codepilot.springbootbasics.entity.Task;
import com.codepilot.springbootbasics.entity.TaskPriority;
import com.codepilot.springbootbasics.entity.TaskStatus;
import com.codepilot.springbootbasics.exception.UserNotFoundException;
import com.codepilot.springbootbasics.repository.CodePilotUserRepository;
import com.codepilot.springbootbasics.repository.ProjectRepository;
import com.codepilot.springbootbasics.repository.TaskRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import com.codepilot.springbootbasics.exception.ResourceNotFoundException;
import com.codepilot.springbootbasics.dto.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@Service
public class TaskService {

    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final WorkspaceMemberService workspaceMemberService;
    private final CodePilotUserRepository codePilotUserRepository;

    public TaskService(
            TaskRepository taskRepository,
            ProjectRepository projectRepository,
            WorkspaceMemberService workspaceMemberService,
            CodePilotUserRepository codePilotUserRepository) {

        this.taskRepository = taskRepository;
        this.projectRepository = projectRepository;
        this.workspaceMemberService = workspaceMemberService;
        this.codePilotUserRepository = codePilotUserRepository;
    }

    private Project getAuthorizedProject(
            Long projectId,
            String authenticatedEmail) {

        Project project = projectRepository.findById(projectId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Project not found with id: " + projectId));

        workspaceMemberService.requireMembership(
                project.getWorkspace().getId(),
                authenticatedEmail);

        return project;
    }

    @Transactional
    public TaskResponse createTask(
            Long projectId,
            TaskCreateRequest request,
            String authenticatedEmail) {

        Project project = getAuthorizedProject(
                projectId, authenticatedEmail);

        workspaceMemberService.requireManager(
                project.getWorkspace().getId(), authenticatedEmail);

        TaskStatus status = request.status() != null
                ? request.status()
                : TaskStatus.TODO;

        TaskPriority priority = request.priority() != null
                ? request.priority()
                : TaskPriority.MEDIUM;

        Task task = new Task(
                request.title(),
                request.description(),
                status,
                priority,
                project
        );

        Task savedTask = taskRepository.save(task);

        return TaskResponse.from(savedTask);
    }


    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> getProjectTasks(
            Long projectId,
            String authenticatedEmail,
            int page,
            int size,
            String sortBy,
            String direction,
            TaskStatus status,
            TaskPriority priority) {

        Project project = getAuthorizedProject(
                projectId, authenticatedEmail);

        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException(
                    "Page must be non-negative and size must be between 1 and 100");
        }

        if (!List.of(
                "id", "title", "description", "status", "priority"
        ).contains(sortBy)) {
            throw new IllegalArgumentException("Invalid task sort field");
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
                taskRepository.findByProjectWithFilters(
                                project.getId(),
                                status,
                                priority,
                                pageable)
                        .map(TaskResponse::from)
        );
    }


    @Transactional(readOnly = true)
    public TaskResponse getTask(
            Long projectId,
            Long taskId,
            String authenticatedEmail) {

        Project project = getAuthorizedProject(
                projectId, authenticatedEmail);

        Task task = taskRepository
                .findByIdAndProject_Id(taskId, project.getId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Task not found with id: " + taskId));

        return TaskResponse.from(task);
    }

    @Transactional
    public TaskResponse updateTask(
            Long projectId,
            Long taskId,
            TaskCreateRequest request,
            String authenticatedEmail) {

        Project project = getAuthorizedProject(
                projectId, authenticatedEmail);

        workspaceMemberService.requireManager(
                project.getWorkspace().getId(), authenticatedEmail);

        Task task = taskRepository
                .findByIdAndProject_Id(taskId, project.getId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Task not found with id: " + taskId));

        task.setTitle(request.title());
        task.setDescription(request.description());


        if (request.priority() != null) {
            task.setPriority(request.priority());
        }

        Task updatedTask = taskRepository.save(task);

        return TaskResponse.from(updatedTask);
    }


    @Transactional
    public TaskResponse assignTask(
            Long projectId,
            Long taskId,
            Long assigneeId,
            String authenticatedEmail) {

        Project project = getAuthorizedProject(
                projectId, authenticatedEmail);

        workspaceMemberService.requireManager(
                project.getWorkspace().getId(),
                authenticatedEmail);

        Task task = taskRepository
                .findByIdAndProject_Id(taskId, project.getId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Task not found with id: " + taskId));

        if (assigneeId == null) {
            task.setAssignee(null);
            return TaskResponse.from(taskRepository.save(task));
        }

        CodePilotUser assignee = codePilotUserRepository
                .findById(assigneeId)
                .orElseThrow(() ->
                        new UserNotFoundException(
                                "Assignee not found with id: " + assigneeId));

        workspaceMemberService.requireMembership(
                project.getWorkspace().getId(),
                assignee.getEmail());

        task.setAssignee(assignee);

        return TaskResponse.from(taskRepository.save(task));
    }



    @Transactional
    public TaskResponse updateTaskDueDate(
            Long projectId,
            Long taskId,
            java.time.LocalDate dueDate,
            String authenticatedEmail) {

        Project project = getAuthorizedProject(
                projectId, authenticatedEmail);

        workspaceMemberService.requireManager(
                project.getWorkspace().getId(),
                authenticatedEmail);

        Task task = taskRepository
                .findByIdAndProject_Id(taskId, project.getId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Task not found with id: " + taskId));

        task.setDueDate(dueDate);

        return TaskResponse.from(taskRepository.save(task));
    }

    @Transactional
    public TaskResponse updateTaskStatus(
            Long projectId,
            Long taskId,
            TaskStatus newStatus,
            String authenticatedEmail) {

        Project project = getAuthorizedProject(
                projectId, authenticatedEmail);

        Task task = taskRepository
                .findByIdAndProject_Id(taskId, project.getId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Task not found with id: " + taskId));

        if (newStatus == null) {
            throw new IllegalArgumentException(
                    "New task status cannot be null");
        }

        TaskStatus currentStatus = task.getStatus();

        boolean validTransition =
                (currentStatus == TaskStatus.TODO
                        && newStatus == TaskStatus.IN_PROGRESS)
                        ||
                        (currentStatus == TaskStatus.IN_PROGRESS
                                && newStatus == TaskStatus.COMPLETED)
                        ||
                        (currentStatus == TaskStatus.COMPLETED
                                && newStatus == TaskStatus.IN_PROGRESS);

        if (!validTransition) {
            throw new IllegalArgumentException(
                    "Invalid task status transition: "
                            + currentStatus + " -> " + newStatus);
        }

        task.setStatus(newStatus);

        return TaskResponse.from(taskRepository.save(task));
    }

    @Transactional
    public void deleteTask(
            Long projectId,
            Long taskId,
            String authenticatedEmail) {

        Project project = getAuthorizedProject(
                projectId, authenticatedEmail);

        workspaceMemberService.requireManager(
                project.getWorkspace().getId(), authenticatedEmail);

        Task task = taskRepository
                .findByIdAndProject_Id(taskId, project.getId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Task not found with id: " + taskId));

        taskRepository.delete(task);
    }
}
