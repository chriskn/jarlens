package com.github.chriskn.jarlens.export.html.dsm

/**
 * Embedded JavaScript for DSM (Dependency Structure Matrix) controls.
 * Self-contained scripts ensure reports work offline without external dependencies.
 */
object DsmScripts {
    /**
     * DSM zoom control initialization script.
     * Handles zoom in/out/reset buttons with support for both canvas and table rendering.
     */
    val zoomControls = """
        const closeBtn = document.getElementById('close-dsm-btn');
        const zoomInBtn = document.getElementById('dsm-zoom-in');
        const zoomOutBtn = document.getElementById('dsm-zoom-out');
        const zoomResetBtn = document.getElementById('dsm-zoom-reset');
        const zoomLevel = document.getElementById('dsm-zoom-level');
        const tableContainer = document.getElementById('dsm-table-container');

        const zoomStep = 0.1;
        const minZoom = 0.5;
        const maxZoom = 2.0;

        function getCurrentZoom() {
            return window.dsmRenderer ? window.dsmRenderer.zoom : (window.dsmCurrentZoom || 1.0);
        }

        function updateZoom(newZoom) {
            if (window.dsmRenderer) {
                // Canvas-based rendering
                window.dsmRenderer.setZoom(newZoom);
                window.dsmRenderer.render();
                zoomLevel.textContent = Math.round(window.dsmRenderer.zoom * 100) + '%';
            } else {
                // Fallback for old table-based rendering
                const currentZoom = Math.max(minZoom, Math.min(maxZoom, newZoom));
                window.dsmCurrentZoom = currentZoom;
                const table = tableContainer.querySelector('.dsm-table');
                if (table) {
                    table.style.transform = 'scale(' + currentZoom + ')';
                    table.style.transformOrigin = 'center center';
                }
                zoomLevel.textContent = Math.round(currentZoom * 100) + '%';
            }
        }

        // Zoom controls - always read current zoom from renderer
        zoomInBtn.addEventListener('click', function() {
            updateZoom(getCurrentZoom() + zoomStep);
        });

        zoomOutBtn.addEventListener('click', function() {
            updateZoom(getCurrentZoom() - zoomStep);
        });

        zoomResetBtn.addEventListener('click', function() {
            updateZoom(1.0);
        });
    """.trimIndent()
}
