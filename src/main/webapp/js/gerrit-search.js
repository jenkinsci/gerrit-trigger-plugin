/*
 *  The MIT License
 *
 *  Copyright 2010 Sony Ericsson Mobile Communications. All rights reserved.
 *
 *  Permission is hereby granted, free of charge, to any person obtaining a copy
 *  of this software and associated documentation files (the "Software"), to deal
 *  in the Software without restriction, including without limitation the rights
 *  to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 *  copies of the Software, and to permit persons to whom the Software is
 *  furnished to do so, subject to the following conditions:
 *
 *  The above copyright notice and this permission notice shall be included in
 *  all copies or substantial portions of the Software.
 *
 *  THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 *  IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 *  FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 *  AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 *  LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 *  OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 *  THE SOFTWARE.
 */

Behaviour.specify(".gt-search__table", "gerrit-search", 0, function(table) {
    const bulkButton = document.getElementById("gt-trigger-selected");
    const selectAll = document.getElementById("gt-select-all");
    const selectAllLabel = document.getElementById("gt-select-all-label");
    const clearButton = document.getElementById("gt-clear-selection");
    const selectedCount = document.getElementById("gt-selected-count");
    const selectedCountLabel = document.getElementById("gt-selected-count-label");

    function getCheckboxes() {
        return Array.from(table.querySelectorAll("input.gt-search__checkbox"));
    }

    function getRowCheckbox(row) {
        return row === null ? null : row.querySelector("input.gt-search__checkbox");
    }

    function updateRowSelection(checkbox) {
        const row = checkbox.closest("tr");
        if (row === null) {
            return;
        }
        const selected = checkbox.checked;
        row.classList.toggle("gt-search__row--selected", selected);
        const details = document.getElementById("rowDetails" + row.id);
        if (details !== null) {
            details.classList.toggle("gt-search__row--selected", selected);
        }
    }

    function syncSelection() {
        const checkboxes = getCheckboxes();
        let selected = 0;
        checkboxes.forEach(function(checkbox) {
            if (checkbox.checked) {
                selected += 1;
            }
        });
        if (selectedCount !== null) {
            selectedCount.textContent = String(selected);
        }
        if (bulkButton !== null) {
            bulkButton.disabled = selected === 0;
        }
        if (clearButton !== null) {
            clearButton.disabled = selected === 0;
        }
        if (selectAll !== null) {
            selectAll.disabled = checkboxes.length === 0;
            selectAll.checked = checkboxes.length > 0 && selected === checkboxes.length;
            selectAll.indeterminate = selected > 0 && selected < checkboxes.length;
        }
    }

    function setCheckbox(checkbox, checked) {
        if (checkbox.checked === checked) {
            return;
        }
        checkbox.checked = checked;
        updateRowSelection(checkbox);
    }

    function setAllCheckboxes(checked) {
        getCheckboxes().forEach(function(checkbox) {
            setCheckbox(checkbox, checked);
        });
        syncSelection();
    }

    function toggleDetails(button) {
        const detailsId = button.getAttribute("aria-controls");
        const details = detailsId === null ? null : document.getElementById(detailsId);
        if (details === null) {
            return;
        }
        const expanded = button.getAttribute("aria-expanded") === "true";
        button.setAttribute("aria-expanded", expanded ? "false" : "true");
        details.classList.toggle("jenkins-hidden", expanded);
    }

    table.addEventListener("click", function(event) {
        const detailsButton = event.target.closest(".gt-search__details");
        if (detailsButton !== null && table.contains(detailsButton)) {
            toggleDetails(detailsButton);
            return;
        }
        const activateCell = event.target.closest(".gt-search__activate");
        if (activateCell === null || !table.contains(activateCell)) {
            return;
        }
        if (event.target.closest("a, button, input, label") !== null) {
            return;
        }
        const row = activateCell.closest("tr");
        const checkbox = getRowCheckbox(row);
        if (checkbox !== null) {
            checkbox.checked = !checkbox.checked;
            updateRowSelection(checkbox);
            syncSelection();
        }
    });

    table.addEventListener("change", function(event) {
        if (event.target instanceof HTMLInputElement
                && event.target.classList.contains("gt-search__checkbox")) {
            updateRowSelection(event.target);
            syncSelection();
        }
    });

    if (selectAll !== null) {
        selectAll.addEventListener("change", function() {
            setAllCheckboxes(selectAll.checked);
        });
    }
    if (clearButton !== null) {
        clearButton.addEventListener("click", function() {
            setAllCheckboxes(false);
        });
    }

    if (selectAllLabel !== null) {
        selectAllLabel.removeAttribute("hidden");
    }
    if (clearButton !== null) {
        clearButton.removeAttribute("hidden");
    }
    if (selectedCountLabel !== null) {
        selectedCountLabel.removeAttribute("hidden");
    }
    getCheckboxes().forEach(updateRowSelection);
    syncSelection();
});

Behaviour.specify(".gt-search__table", "gerrit-search-columns", 0, function(table) {
    const thead = table.getElementsByTagName("thead")[0];
    if (!thead || thead.rows.length === 0) {
        return;
    }
    const cols = Array.from(table.getElementsByTagName("col"));
    const headerCells = Array.from(thead.rows[0].cells);
    if (cols.length === 0 || cols.length !== headerCells.length) {
        return;
    }
    const storageKey = "gerrit-trigger-table-column-widths";
    const resizeLabel = table.getAttribute("data-resize-label") || "Resize column";
    const minWidth = 28;

    function applyPercentages(percentages) {
        if (!Array.isArray(percentages) || percentages.length !== cols.length) {
            return;
        }
        if (!percentages.every(function(value) {
            return typeof value === "number" && Number.isFinite(value) && value > 0;
        })) {
            return;
        }
        const sum = percentages.reduce(function(total, value) {
            return total + value;
        }, 0);
        if (!(sum > 0)) {
            return;
        }
        cols.forEach(function(col, index) {
            col.style.width = (percentages[index] / sum * 100) + "%";
        });
    }

    function currentWidths() {
        const widths = headerCells.map(function(cell) {
            return cell.getBoundingClientRect().width;
        });
        const total = widths.reduce(function(sum, width) {
            return sum + width;
        }, 0);
        return total > 0 ? {widths: widths, total: total} : null;
    }

    function saveWidths() {
        const state = currentWidths();
        if (state === null) {
            return;
        }
        const percentages = state.widths.map(function(width) {
            return Math.round(width / state.total * 10000) / 100;
        });
        try {
            window.localStorage.setItem(storageKey, JSON.stringify(percentages));
        } catch (ignored) {
            // Storage can be unavailable; resizing still works for this page view.
        }
    }

    function resetWidths() {
        cols.forEach(function(col) {
            col.style.removeProperty("width");
        });
        try {
            window.localStorage.removeItem(storageKey);
        } catch (ignored) {
            // Ignore unavailable storage.
        }
    }

    function resizeWidths(startWidths, resizedIndex, targetWidth) {
        const total = startWidths.reduce(function(sum, width) {
            return sum + width;
        }, 0);
        if (!(total > 0)) {
            return null;
        }
        const maxWidth = total - minWidth * (startWidths.length - 1);
        const width = Math.max(minWidth, Math.min(targetWidth, maxWidth));
        const result = startWidths.slice();
        result[resizedIndex] = width;
        let remaining = total - width;
        let pending = [];
        for (let i = 0; i < startWidths.length; i++) {
            if (i !== resizedIndex) {
                pending.push(i);
            }
        }
        while (pending.length > 0) {
            const base = pending.reduce(function(sum, index) {
                return sum + startWidths[index];
            }, 0);
            let clamped = false;
            const next = [];
            for (let i = 0; i < pending.length; i++) {
                const index = pending[i];
                const candidate = base > 0
                    ? remaining * startWidths[index] / base
                    : remaining / pending.length;
                if (candidate < minWidth) {
                    result[index] = minWidth;
                    remaining -= minWidth;
                    clamped = true;
                } else {
                    next.push(index);
                }
            }
            if (!clamped) {
                for (let i = 0; i < next.length; i++) {
                    const index = next[i];
                    result[index] = base > 0
                        ? remaining * startWidths[index] / base
                        : remaining / next.length;
                }
                break;
            }
            pending = next;
        }
        return result;
    }

    function applyPixelWidths(widths) {
        if (widths === null) {
            return;
        }
        const total = widths.reduce(function(sum, width) {
            return sum + width;
        }, 0);
        if (!(total > 0)) {
            return;
        }
        applyPercentages(widths.map(function(width) {
            return width / total * 100;
        }));
    }

    try {
        const stored = JSON.parse(window.localStorage.getItem(storageKey));
        applyPercentages(stored);
    } catch (ignored) {
        // Ignore missing or invalid stored widths.
    }

    headerCells.forEach(function(cell, index) {
        const resizer = document.createElement("span");
        resizer.className = "gt-col-resizer";
        resizer.setAttribute("role", "separator");
        resizer.setAttribute("aria-orientation", "vertical");
        resizer.setAttribute("tabindex", "0");
        const headerText = cell.textContent.trim();
        resizer.setAttribute("aria-label", headerText ? resizeLabel + " " + headerText : resizeLabel);
        resizer.title = resizeLabel;
        cell.appendChild(resizer);

        let dragging = false;
        let startX = 0;
        let startWidths = [];

        resizer.addEventListener("pointerdown", function(event) {
            const state = currentWidths();
            if (state === null) {
                return;
            }
            dragging = true;
            startX = event.clientX;
            startWidths = state.widths;
            if (resizer.setPointerCapture) {
                resizer.setPointerCapture(event.pointerId);
            }
            event.preventDefault();
            event.stopPropagation();
        });

        resizer.addEventListener("pointermove", function(event) {
            if (!dragging) {
                return;
            }
            const widths = resizeWidths(startWidths, index, startWidths[index] + event.clientX - startX);
            applyPixelWidths(widths);
        });

        function stopDragging(event) {
            if (!dragging) {
                return;
            }
            dragging = false;
            if (resizer.hasPointerCapture && resizer.hasPointerCapture(event.pointerId)) {
                resizer.releasePointerCapture(event.pointerId);
            }
            saveWidths();
        }

        resizer.addEventListener("pointerup", stopDragging);
        resizer.addEventListener("pointercancel", stopDragging);

        resizer.addEventListener("keydown", function(event) {
            if (event.key !== "ArrowLeft" && event.key !== "ArrowRight") {
                return;
            }
            const state = currentWidths();
            if (state === null) {
                return;
            }
            const delta = event.key === "ArrowLeft" ? -16 : 16;
            const widths = resizeWidths(state.widths, index, state.widths[index] + delta);
            applyPixelWidths(widths);
            saveWidths();
            event.preventDefault();
            event.stopPropagation();
        });

        resizer.addEventListener("dblclick", function(event) {
            event.preventDefault();
            event.stopPropagation();
            resetWidths();
        });
    });
});

Behaviour.specify(".gt-search__table", "gerrit-search-project-sort", 0, function(table) {
    const tbody = table.getElementsByTagName("tbody")[0];
    const sortButton = table.querySelector(".gt-search__sort[data-sort-column='project']");
    if (tbody === undefined || sortButton === null) {
        return;
    }
    const headerCell = sortButton.closest("th");
    const storageKey = "gerrit-trigger-project-sort";
    const rows = Array.from(tbody.rows).filter(function(row) {
        return row.id && !row.classList.contains("gDetails") && row.hasAttribute("data-project");
    });
    if (headerCell === null || rows.length === 0) {
        return;
    }
    rows.forEach(function(row, index) {
        row.setAttribute("data-sort-index", String(index));
    });

    function detailsRowFor(row) {
        const details = document.getElementById("rowDetails" + row.id);
        return details !== null && details.parentNode === tbody ? details : null;
    }

    function appendRowGroup(row) {
        const details = detailsRowFor(row);
        tbody.appendChild(row);
        if (details !== null) {
            tbody.appendChild(details);
        }
    }

    function compareRows(a, b, direction) {
        const aProject = (a.getAttribute("data-project") || "").toLowerCase();
        const bProject = (b.getAttribute("data-project") || "").toLowerCase();
        let comparison = 0;
        if (aProject < bProject) {
            comparison = -1;
        } else if (aProject > bProject) {
            comparison = 1;
        }
        if (comparison !== 0) {
            return direction === "descending" ? -comparison : comparison;
        }
        return Number(a.getAttribute("data-sort-index")) - Number(b.getAttribute("data-sort-index"));
    }

    function applySort(state) {
        headerCell.setAttribute("aria-sort", state);
        if (state === "none") {
            rows.forEach(appendRowGroup);
        } else {
            rows.slice().sort(function(a, b) {
                return compareRows(a, b, state);
            }).forEach(appendRowGroup);
        }
        try {
            if (state === "none") {
                window.localStorage.removeItem(storageKey);
            } else {
                window.localStorage.setItem(storageKey, state);
            }
        } catch (ignored) {
            // Storage can be unavailable; sorting still works for this page view.
        }
    }

    function readSavedState() {
        try {
            const stored = window.localStorage.getItem(storageKey);
            if (stored === "ascending" || stored === "descending") {
                return stored;
            }
        } catch (ignored) {
            // Ignore unavailable or invalid stored state.
        }
        return "none";
    }

    let state = readSavedState();
    if (state === "none") {
        headerCell.setAttribute("aria-sort", "none");
    } else {
        applySort(state);
    }

    sortButton.addEventListener("click", function(event) {
        event.preventDefault();
        event.stopPropagation();
        if (state === "none") {
            state = "ascending";
        } else if (state === "ascending") {
            state = "descending";
        } else {
            state = "none";
        }
        applySort(state);
    });
});

Behaviour.specify(".gt-server-switch", "gerrit-search-server-switch", 0, function(select) {
    select.addEventListener("change", function() {
        if (select.form !== null) {
            select.form.submit();
        }
    });
});

Behaviour.specify(".gt-manual-trigger", "gerrit-search-top-area", 0, function(container) {
    const topArea = container.querySelector(".gt-top-area");
    if (topArea === null) {
        return;
    }
    const toolbar = container.querySelector(".gt-results-toolbar");

    function updateStickyOffsets() {
        const topHeight = topArea.getBoundingClientRect().height;
        container.style.setProperty("--gt-top-area-height", Math.ceil(topHeight) + "px");
        const toolbarHeight = toolbar === null ? 0 : toolbar.getBoundingClientRect().height;
        container.style.setProperty("--gt-results-toolbar-height", Math.ceil(toolbarHeight) + "px");
        container.classList.add("gt-top-area-ready");
    }

    updateStickyOffsets();
    if (window.ResizeObserver) {
        try {
            const observer = new window.ResizeObserver(updateStickyOffsets);
            observer.observe(topArea);
            if (toolbar !== null) {
                observer.observe(toolbar);
            }
        } catch (ignored) {
            // Fall back to resize events when ResizeObserver is unavailable.
        }
    }
    window.addEventListener("resize", updateStickyOffsets);
});
