package com.hub.dependabot.data

import kotlinx.serialization.Serializable

@Serializable
data class MultiEcosystemGroup(
    val id: String,
    val name: String,
    val scheduleInterval: String, // "daily", "weekly"
    val assignees: List<String>,
    val labels: List<String>,
    val milestone: Int?,
    val targetBranch: String = "main"
)

@Serializable
data class EcosystemUpdate(
    val id: String,
    val packageEcosystem: String, // "docker", "terraform", "npm", "bundler", "pip", "go"
    val directory: String,
    val patterns: List<String>,
    val additionalAssignees: List<String> = emptyList(),
    val additionalLabels: List<String> = emptyList(),
    val multiEcosystemGroup: String // group id
)

@Serializable
data class DependabotPR(
    val id: String,
    val title: String,
    val groupName: String,
    val ecosystems: List<String>,
    val branchName: String,
    val status: String, // "Open", "Merged", "Review"
    val updatedFilesCount: Int,
    val createdAt: String,
    val description: String
)

@Serializable
data class UseCaseInfo(
    val title: String,
    val category: String,
    val summary: String,
    val details: String,
    val exampleConfigSnippet: String
)
