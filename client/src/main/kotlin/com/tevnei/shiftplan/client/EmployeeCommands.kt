package com.tevnei.shiftplan.client

import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.multiple
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.types.boolean
import com.github.ajalt.clikt.parameters.types.int
import com.tevnei.shiftplan.shared.CreateEmployeeRequest
import com.tevnei.shiftplan.shared.Employee
import com.tevnei.shiftplan.shared.EmployeeId
import com.tevnei.shiftplan.shared.UpdateEmployeeRequest

internal fun employeeCommands() = Group("employee", "Manage employee profiles and qualifications.").subcommands(
    ListEmployee(),
    GetEmployee(),
    CreateEmployee(),
    UpdateEmployee(),
    DeleteEmployee(),
)

private class ListEmployee : Operation("list", "List employees matching optional filters.") {
    private val active by option("--active", help = "Active status (true or false).").boolean()
    private val role by option("--role", help = "Filter by role ID.")

    override suspend fun execute(client: ShiftPlanClient): String =
        show(client.employees.list(active, role)) {
            employeeTable(it)
        }
}

private class GetEmployee : Operation("get", "Show an employee by ID.") {
    private val employee by resourceId("EMPLOYEE_ID")

    override suspend fun execute(client: ShiftPlanClient): String =
        show(client.employees.get(EmployeeId(employee))) {
            employeeTable(listOf(it))
        }
}

private class CreateEmployee : Operation("create", "Create an active employee.") {
    private val name by option("--name", help = "Employee display name.").required()
    private val roles by option("--role", help = "Role ID. Repeat for multiple roles.").multiple()
    private val minutes by option("--max-weekly-minutes", help = "Weekly work limit in minutes.").int().required()

    override suspend fun execute(client: ShiftPlanClient): String =
        show(client.employees.create(CreateEmployeeRequest(name, roles.toSet(), minutes))) {
            "OK  Created employee ${it.id.value.clean()}"
        }
}

private class UpdateEmployee : Operation("update", "Change selected employee fields. Roles replace the full set.") {
    private val employee by resourceId("EMPLOYEE_ID")
    private val name by option("--name", help = "Employee display name.")
    private val roles by option("--role", help = "Role ID. Repeat for multiple roles.").multiple()
    private val clear by option("--clear-roles", help = "Remove all roles.").flag()
    private val active by option("--active", help = "Active status (true or false).").boolean()
    private val minutes by option("--max-weekly-minutes", help = "Weekly work limit in minutes.").int()

    override suspend fun execute(client: ShiftPlanClient): String {
        if (clear && roles.isNotEmpty()) throw UsageError("Use either --role or --clear-roles.")
        val roleIds = roles.toSet().takeIf { clear || it.isNotEmpty() }
        checkPatch(name, roleIds, active, minutes)
        val request = UpdateEmployeeRequest(name, roleIds, active, minutes)
        return show(client.employees.update(EmployeeId(employee), request)) {
            "OK  Updated employee ${it.id.value.clean()}"
        }
    }
}

private class DeleteEmployee : Operation("delete", "Delete an unassigned employee.") {
    private val employee by resourceId("EMPLOYEE_ID")

    override suspend fun execute(client: ShiftPlanClient): String {
        client.employees.delete(EmployeeId(employee))
        return done("Deleted employee $employee.")
    }
}
