package com.yourapp

import com.yourapp.viewmodel.MapViewModel
import com.yourapp.viewmodel.MapViewport
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapViewportReloadPolicyTest {
    @Test
    fun `reload required when no previous viewport`() {
        val next = MapViewport(36.16, -86.77, 36.10, 36.22, -86.83, -86.71)
        assertTrue(MapViewModel.shouldReload(previous = null, next = next))
    }

    @Test
    fun `reload skipped when new viewport still inside padded previous bounds`() {
        val previous = MapViewport(36.16, -86.77, 36.10, 36.22, -86.83, -86.71)
        val next = MapViewport(36.17, -86.76, 36.11, 36.23, -86.82, -86.70)
        assertFalse(MapViewModel.shouldReload(previous, next))
    }

    @Test
    fun `reload required for substantial map move`() {
        val previous = MapViewport(36.16, -86.77, 36.10, 36.22, -86.83, -86.71)
        val next = MapViewport(36.30, -86.60, 36.24, 36.36, -86.66, -86.54)
        assertTrue(MapViewModel.shouldReload(previous, next))
    }

    @Test
    fun `reload required when zooming out past padded previous bounds`() {
        val previous = MapViewport(36.16, -86.77, 36.10, 36.22, -86.83, -86.71)
        val next = MapViewport(36.16, -86.77, 35.95, 36.37, -86.95, -86.59)
        assertTrue(MapViewModel.shouldReload(previous, next))
    }

    @Test
    fun `reload skipped when zooming in inside padded previous bounds`() {
        val previous = MapViewport(36.16, -86.77, 36.10, 36.22, -86.83, -86.71)
        val next = MapViewport(36.16, -86.77, 36.13, 36.19, -86.80, -86.74)
        assertFalse(MapViewModel.shouldReload(previous, next))
    }
}
