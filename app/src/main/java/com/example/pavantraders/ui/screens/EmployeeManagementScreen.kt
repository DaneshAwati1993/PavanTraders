
package com.example.pavantraders.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import com.example.pavantraders.data.database.User
import com.example.pavantraders.data.repository.AuthRepository
import kotlinx.coroutines.launch

@Composable
fun EmployeeManagementScreen(
    repository: AuthRepository,
    ownerUserId: Long
) {
    val employees by repository
        .getEmployees(ownerUserId)
        .collectAsState(initial = emptyList())

    val scope = rememberCoroutineScope()

    var showAddDialog by remember { mutableStateOf(false) }
    var resetEmployee by remember { mutableStateOf<User?>(null) }
    var message by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var isWorking by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            "Employee Management",
            style = MaterialTheme.typography.headlineSmall
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text("Manage employee accounts and access.")

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { showAddDialog = true },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isWorking
        ) {
            Text("Add New Employee")
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (message.isNotBlank()) {
            Text(
                text = message,
                color = if (isError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            "Employee Accounts (${employees.size})",
            style = MaterialTheme.typography.titleMedium
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (employees.isEmpty()) {
            Text("No employee accounts created yet.")
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = employees,
                    key = { it.id }
                ) { employee ->

                    EmployeeCard(
                        employee = employee,
                        enabled = !isWorking,
                        onToggleStatus = {
                            scope.launch {
                                isWorking = true

                                val result = repository.setUserActive(
                                    ownerUserId = ownerUserId,
                                    employeeUserId = employee.id,
                                    active = !employee.isActive
                                )

                                isError = result.isFailure
                                message = result.exceptionOrNull()?.message
                                    ?: "Employee status updated."

                                isWorking = false
                            }
                        },
                        onResetPassword = {
                            resetEmployee = employee
                        }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddEmployeeDialog(
            onDismiss = {
                showAddDialog = false
            },
            onCreate = { userId, password ->
                scope.launch {
                    isWorking = true

                    val result = repository.createEmployee(
                        ownerUserId = ownerUserId,
                        userId = userId,
                        password = password
                    )

                    isError = result.isFailure
                    message = result.exceptionOrNull()?.message
                        ?: "Employee created successfully."

                    isWorking = false
                    showAddDialog = false
                }
            }
        )
    }

    resetEmployee?.let { employee ->
        ResetEmployeePasswordDialog(
            employee = employee,
            onDismiss = {
                resetEmployee = null
            },
            onReset = { password ->
                scope.launch {
                    isWorking = true

                    val result = repository.changePassword(
                        ownerUserId = ownerUserId,
                        employeeUserId = employee.id,
                        newPassword = password
                    )

                    isError = result.isFailure
                    message = result.exceptionOrNull()?.message
                        ?: "Employee password reset successfully."

                    isWorking = false
                    resetEmployee = null
                }
            }
        )
    }
}

@Composable
private fun EmployeeCard(
    employee: User,
    enabled: Boolean,
    onToggleStatus: () -> Unit,
    onResetPassword: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                employee.userId,
                style = MaterialTheme.typography.titleMedium
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                if (employee.isActive) "Active" else "Inactive",
                color = if (employee.isActive) {
                    Color(0xFF16803C)
                } else {
                    MaterialTheme.colorScheme.error
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onToggleStatus,
                    enabled = enabled
                ) {
                    Text(
                        if (employee.isActive) {
                            "Deactivate"
                        } else {
                            "Activate"
                        }
                    )
                }

                OutlinedButton(
                    onClick = onResetPassword,
                    enabled = enabled
                ) {
                    Text("Reset Password")
                }
            }
        }
    }
}

@Composable
private fun AddEmployeeDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit
) {
    var userId by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Employee") },
        text = {
            Column {
                OutlinedTextField(
                    value = userId,
                    onValueChange = { userId = it },
                    label = { Text("Employee User ID") },
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onCreate(userId.trim(), password)
                },
                enabled = userId.isNotBlank() && password.length >= 8
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ResetEmployeePasswordDialog(
    employee: User,
    onDismiss: () -> Unit,
    onReset: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reset Password") },
        text = {
            Column {
                Text("Employee: ${employee.userId}")

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("New Password") },
                    singleLine = true
                )

                Text(
                    "Minimum 8 characters.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onReset(password) },
                enabled = password.length >= 8
            ) {
                Text("Reset")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
