/**
 * SyncBazar Network Search Client Controllers
 */

const currentUser = checkAuth();

// Submit global store queries (replicates perform_search)
function submitNetworkSearch(event) {
    if (event) event.preventDefault();

    const query = $("#search-input").val().trim();

    if (!query) {
        alert("Please enter a search term");
        return;
    }

    $("#results-heading-text").html(`Search results for: '<strong>${escapeHtml(query)}</strong>'`);

    try {
        // Query items directly from simulated database
        const items = LocalDB.getItems(query);
        renderSearchResults(items, query);
    } catch (err) {
        console.error("Network search execution failed:", err);
        $("#search-results-list").html(`
            <tr>
                <td colspan="6" class="text-center text-danger py-4 fw-bold">
                    Failed to query simulated local network database.
                </td>
            </tr>
        `);
        $("#search-status-text").text("Error during search.");
    }
}

// Render search results grid (matches search_view.py result display)
function renderSearchResults(items, query) {
    let html = "";

    if (items && items.length > 0) {
        items.forEach(item => {
            let badgeClass = "";
            if (item.quantity === 0) {
                badgeClass = "bg-danger";
            } else if (item.quantity < item.reorder_level) {
                badgeClass = "bg-warning text-dark";
            } else {
                badgeClass = "bg-success";
            }

            html += `
                <tr>
                    <td class="fw-bold">${item.item_name}</td>
                    <td><span class="badge bg-secondary opacity-75">${item.category}</span></td>
                    <td><span class="fw-semibold text-secondary">🏪 ${item.location}</span></td>
                    <td class="fw-semibold">${item.quantity}</td>
                    <td class="text-primary fw-bold">${formatCurrency(item.unit_price)}</td>
                    <td>
                        <span class="badge ${badgeClass} px-3 py-2 text-uppercase fw-bold" style="font-size: 0.72rem; border-radius: 20px;">
                            ${item.status}
                        </span>
                    </td>
                </tr>
            `;
        });
        
        $("#search-status-text").html(`Found <strong>${items.length}</strong> results for '${escapeHtml(query)}'`);
    } else {
        html = `
            <tr>
                <td colspan="6" class="text-center py-4 text-muted fw-semibold">
                    No results found across network for '${escapeHtml(query)}'
                </td>
            </tr>
        `;
        $("#search-status-text").html(`No results found for '${escapeHtml(query)}'`);
    }

    $("#search-results-list").html(html);
}

// Clear search (replicates clear_search)
function clearNetworkSearch() {
    $("#search-input").val("");
    $("#results-heading-text").text("Enter search term to find items across all stores");
    $("#search-results-list").html(`
        <tr>
            <td colspan="6" class="text-center py-4 text-muted">
                Waiting for search terms...
            </td>
        </tr>
    `);
    $("#search-status-text").text("Ready to search");
}

// Helper to escape HTML tags and prevent XSS injection
function escapeHtml(text) {
    return text
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;")
        .replace(/'/g, "&#039;");
}
