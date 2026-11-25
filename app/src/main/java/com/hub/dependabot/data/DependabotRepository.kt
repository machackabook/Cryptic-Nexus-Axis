package com.hub.dependabot.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object DependabotRepository {

    private val _groups = MutableStateFlow(
        listOf(
            MultiEcosystemGroup(
                id = "infrastructure",
                name = "Infrastructure updates",
                scheduleInterval = "weekly",
                assignees = listOf("@platform-team"),
                labels = listOf("infrastructure", "dependencies"),
                milestone = 10,
                targetBranch = "main"
            ),
            MultiEcosystemGroup(
                id = "full-stack",
                name = "Full-stack application updates",
                scheduleInterval = "daily",
                assignees = listOf("@full-stack-team"),
                labels = listOf("full-stack", "web"),
                milestone = 12,
                targetBranch = "main"
            ),
            MultiEcosystemGroup(
                id = "grpc-sync",
                name = "gRPC Protocol Sync",
                scheduleInterval = "weekly",
                assignees = listOf("@api-core"),
                labels = listOf("protocols", "grpc"),
                milestone = 8,
                targetBranch = "main"
            )
        )
    )
    val groups: StateFlow<List<MultiEcosystemGroup>> = _groups.asStateFlow()

    private val _updates = MutableStateFlow(
        listOf(
            EcosystemUpdate(
                id = "up-1",
                packageEcosystem = "docker",
                directory = "/",
                patterns = listOf("nginx", "redis", "postgres"),
                additionalAssignees = listOf("@docker-admin"),
                additionalLabels = listOf("docker"),
                multiEcosystemGroup = "infrastructure"
            ),
            EcosystemUpdate(
                id = "up-2",
                packageEcosystem = "terraform",
                directory = "/",
                patterns = listOf("aws", "terraform-*"),
                multiEcosystemGroup = "infrastructure"
            ),
            EcosystemUpdate(
                id = "up-3",
                packageEcosystem = "npm",
                directory = "/frontend",
                patterns = listOf("react", "lodash", "@types/*"),
                additionalLabels = listOf("frontend"),
                multiEcosystemGroup = "full-stack"
            ),
            EcosystemUpdate(
                id = "up-4",
                packageEcosystem = "bundler",
                directory = "/backend",
                patterns = listOf("rails", "pg", "sidekiq"),
                additionalAssignees = listOf("@backend-dev"),
                multiEcosystemGroup = "full-stack"
            ),
            EcosystemUpdate(
                id = "up-5",
                packageEcosystem = "npm",
                directory = "/services/gateway",
                patterns = listOf("@grpc/grpc-js", "@protobufjs/*"),
                multiEcosystemGroup = "grpc-sync"
            ),
            EcosystemUpdate(
                id = "up-6",
                packageEcosystem = "bundler",
                directory = "/services/auth",
                patterns = listOf("grpc-tools", "google-protobuf"),
                multiEcosystemGroup = "grpc-sync"
            )
        )
    )
    val updates: StateFlow<List<EcosystemUpdate>> = _updates.asStateFlow()

    private val _pullRequests = MutableStateFlow(
        listOf(
            DependabotPR(
                id = "pr-101",
                title = "Bump infrastructure group dependencies (Docker + Terraform)",
                groupName = "infrastructure",
                ecosystems = listOf("docker", "terraform"),
                branchName = "dependabot/groups/infrastructure",
                status = "Open",
                updatedFilesCount = 4,
                createdAt = "2 hours ago",
                description = "Updates nginx (1.25.1 -> 1.25.4), redis (7.0 -> 7.2), and AWS terraform provider (5.12 -> 5.31)."
            ),
            DependabotPR(
                id = "pr-102",
                title = "Bump full-stack group dependencies (npm + bundler)",
                groupName = "full-stack",
                ecosystems = listOf("npm", "bundler"),
                branchName = "dependabot/groups/full-stack",
                status = "Review",
                updatedFilesCount = 7,
                createdAt = "Yesterday",
                description = "Consolidated update for React frontend components and Rails backend gems."
            ),
            DependabotPR(
                id = "pr-103",
                title = "Bump gRPC Protocol Sync (Node.js + Ruby)",
                groupName = "grpc-sync",
                ecosystems = listOf("npm", "bundler"),
                branchName = "dependabot/groups/grpc-sync",
                status = "Merged",
                updatedFilesCount = 2,
                createdAt = "3 days ago",
                description = "Synchronizes protocol buffer versions across Node.js and Ruby microservices."
            )
        )
    )
    val pullRequests: StateFlow<List<DependabotPR>> = _pullRequests.asStateFlow()

    val useCases = listOf(
        UseCaseInfo(
            title = "Infrastructure Projects",
            category = "Infrastructure",
            summary = "Combine Docker containers, Terraform AWS modules, and automation scripts.",
            details = "Infrastructure code often uses multiple technologies. Grouping these updates together simplifies review and deployment coordination so you can deploy changes as a unit.",
            exampleConfigSnippet = "multi-ecosystem-groups:\n  infrastructure:\n    schedule:\n      interval: \"weekly\"\n    assignees: [\"@platform-team\"]\n    milestone: 10"
        ),
        UseCaseInfo(
            title = "Full-stack Applications",
            category = "Web & Mobile",
            summary = "Update frontend (React) and backend (Rails/Node) dependencies together.",
            details = "Frontend and backend often depend on each other. Updating them together ensures you can test the full application stack in one go.",
            exampleConfigSnippet = "multi-ecosystem-groups:\n  full-stack:\n    schedule:\n      interval: \"daily\"\n    assignees: [\"@full-stack-team\"]"
        ),
        UseCaseInfo(
            title = "Cross-Platform Libraries",
            category = "Protocols",
            summary = "Keep gRPC and Protocol Buffers synchronized across multiple languages.",
            details = "Protocol libraries need to stay compatible across different language implementations. Updating them together prevents version mismatches.",
            exampleConfigSnippet = "multi-ecosystem-groups:\n  grpc-sync:\n    schedule:\n      interval: \"weekly\"\n    assignees: [\"@api-core\"]"
        ),
        UseCaseInfo(
            title = "Monorepos with Multiple Services",
            category = "Monorepo",
            summary = "Group updates by team responsibility or deployment cadence.",
            details = "Different teams own different parts of the monorepo, and updates should be routed to appropriate reviewers with distinct schedules.",
            exampleConfigSnippet = "multi-ecosystem-groups:\n  backend-services:\n    schedule:\n      interval: \"weekly\"\n    assignees: [\"@backend-team\"]"
        )
    )

    fun addGroup(group: MultiEcosystemGroup) {
        _groups.value = _groups.value + group
    }

    fun addUpdate(update: EcosystemUpdate) {
        _updates.value = _updates.value + update
    }

    fun updatePRStatus(prId: String, newStatus: String) {
        _pullRequests.value = _pullRequests.value.map {
            if (it.id == prId) it.copy(status = newStatus) else it
        }
    }
}
