package com.example

import com.example.data.local.AppPermission
import com.example.data.local.OrderStatus
import com.example.data.local.OrderType
import com.example.data.local.RolePermissionPolicy
import com.example.data.local.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RolePermissionPolicyTest {

    @Test
    fun ownerHasFullAccessAcrossAllPermissions() {
        val ownerPermissions = RolePermissionPolicy.permissionsFor(UserRole.OWNER)
        assertEquals(AppPermission.entries.toSet(), ownerPermissions)
        assertTrue(RolePermissionPolicy.hasPermission(UserRole.OWNER, AppPermission.MANAGE_ACCESS_ROLES))
        assertTrue(RolePermissionPolicy.hasPermission(UserRole.OWNER, AppPermission.EDIT_MENU))
        assertTrue(RolePermissionPolicy.hasPermission(UserRole.OWNER, AppPermission.EDIT_CUSTOMER))
    }

    @Test
    fun menuAndCustomerEditingRestrictedExclusivelyToOwnerAndAdmin() {
        val rolesAllowedToEditCatalog = UserRole.entries.filter {
            RolePermissionPolicy.hasPermission(it, AppPermission.EDIT_MENU) ||
                RolePermissionPolicy.hasPermission(it, AppPermission.EDIT_CUSTOMER)
        }.toSet()

        assertEquals(setOf(UserRole.OWNER, UserRole.ADMIN), rolesAllowedToEditCatalog)

        assertFalse(RolePermissionPolicy.hasPermission(UserRole.ADMIN, AppPermission.MANAGE_ACCESS_ROLES))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.KASIR, AppPermission.EDIT_MENU))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.KASIR, AppPermission.EDIT_CUSTOMER))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.STAF_DAPUR, AppPermission.EDIT_MENU))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.STAF_DAPUR, AppPermission.EDIT_CUSTOMER))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.KURIR, AppPermission.EDIT_MENU))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.KURIR, AppPermission.EDIT_CUSTOMER))
    }

    @Test
    fun kasirCanCreateOrdersAndRecordPaymentsButCannotIssueRefunds() {
        assertTrue(RolePermissionPolicy.hasPermission(UserRole.KASIR, AppPermission.CREATE_ORDER))
        assertTrue(RolePermissionPolicy.hasPermission(UserRole.KASIR, AppPermission.RECORD_PAYMENT))
        assertTrue(RolePermissionPolicy.hasPermission(UserRole.KASIR, AppPermission.CANCEL_ORDER))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.KASIR, AppPermission.ISSUE_REFUND))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.KASIR, AppPermission.VIEW_FINANCIALS))

        assertEquals(
            OrderStatus.CONFIRMED,
            RolePermissionPolicy.nextOrderStatus(UserRole.KASIR, OrderStatus.NEW, OrderType.DELIVERY)
        )
        assertNull(
            RolePermissionPolicy.nextOrderStatus(UserRole.KASIR, OrderStatus.CONFIRMED, OrderType.DELIVERY)
        )
        assertEquals(
            OrderStatus.COMPLETED,
            RolePermissionPolicy.nextOrderStatus(UserRole.KASIR, OrderStatus.READY_FOR_PICKUP, OrderType.PICKUP)
        )
    }

    @Test
    fun stafDapurCanAdvanceKitchenStatusesAndToggleStockOnly() {
        assertTrue(RolePermissionPolicy.hasPermission(UserRole.STAF_DAPUR, AppPermission.ADVANCE_KITCHEN_ORDER))
        assertTrue(RolePermissionPolicy.hasPermission(UserRole.STAF_DAPUR, AppPermission.TOGGLE_MENU_STOCK))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.STAF_DAPUR, AppPermission.RECORD_PAYMENT))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.STAF_DAPUR, AppPermission.CANCEL_ORDER))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.STAF_DAPUR, AppPermission.VIEW_FINANCIALS))

        assertEquals(
            OrderStatus.PROCESSING,
            RolePermissionPolicy.nextOrderStatus(UserRole.STAF_DAPUR, OrderStatus.CONFIRMED, OrderType.PICKUP)
        )
        assertEquals(
            OrderStatus.READY_FOR_PICKUP,
            RolePermissionPolicy.nextOrderStatus(UserRole.STAF_DAPUR, OrderStatus.PROCESSING, OrderType.PICKUP)
        )
        assertEquals(
            OrderStatus.OUT_FOR_DELIVERY,
            RolePermissionPolicy.nextOrderStatus(UserRole.STAF_DAPUR, OrderStatus.PROCESSING, OrderType.DELIVERY)
        )
        assertNull(
            RolePermissionPolicy.nextOrderStatus(UserRole.STAF_DAPUR, OrderStatus.OUT_FOR_DELIVERY, OrderType.DELIVERY)
        )
    }

    @Test
    fun kurirHandlesDeliveryFulfillmentOnly() {
        assertTrue(RolePermissionPolicy.hasPermission(UserRole.KURIR, AppPermission.COMPLETE_DELIVERY_ORDER))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.KURIR, AppPermission.CREATE_ORDER))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.KURIR, AppPermission.RECORD_PAYMENT))

        assertEquals(
            OrderStatus.OUT_FOR_DELIVERY,
            RolePermissionPolicy.nextOrderStatus(UserRole.KURIR, OrderStatus.CONFIRMED, OrderType.DELIVERY)
        )
        assertEquals(
            OrderStatus.COMPLETED,
            RolePermissionPolicy.nextOrderStatus(UserRole.KURIR, OrderStatus.OUT_FOR_DELIVERY, OrderType.DELIVERY)
        )
        assertNull(
            RolePermissionPolicy.nextOrderStatus(UserRole.KURIR, OrderStatus.CONFIRMED, OrderType.PICKUP)
        )
    }

    @Test
    fun receiptPrintingAndSharingAllowedForKasirAdminOwnerOnly() {
        val allowed = UserRole.entries.filter {
            RolePermissionPolicy.hasPermission(it, AppPermission.PRINT_RECEIPT)
        }.toSet()
        assertEquals(setOf(UserRole.OWNER, UserRole.ADMIN, UserRole.KASIR), allowed)
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.STAF_DAPUR, AppPermission.PRINT_RECEIPT))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.KURIR, AppPermission.PRINT_RECEIPT))
    }

    @Test
    fun orderEditingAllowedForOwnerAdminKasirOnly() {
        val allowed = UserRole.entries.filter {
            RolePermissionPolicy.hasPermission(it, AppPermission.EDIT_ORDER)
        }.toSet()
        assertEquals(setOf(UserRole.OWNER, UserRole.ADMIN, UserRole.KASIR), allowed)
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.STAF_DAPUR, AppPermission.EDIT_ORDER))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.KURIR, AppPermission.EDIT_ORDER))
    }

    @Test(expected = SecurityException::class)
    fun requirePermissionThrowsSecurityExceptionForUnauthorizedRole() {
        RolePermissionPolicy.requirePermission(UserRole.KASIR, AppPermission.EDIT_MENU)
    }
}
