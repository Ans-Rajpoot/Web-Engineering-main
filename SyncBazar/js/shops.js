/**
 * SyncBazar Shop Network Management Client Controllers
 */

const currentUser = checkAuth();
let shopModal = null;
let editShopId = null;

$(document).ready(function() {
    if (currentUser) {
        // Initialize Bootstrap Modal
        shopModal = new bootstrap.Modal(document.getElementById('addShopModal'));

        loadShops();
    }
});

// Load registered shop details from simulated database
function loadShops() {
    try {
        const shops = LocalDB.getShops();
        renderShops(shops);
    } catch (err) {
        console.error("Failed to load shops:", err);
        $("#shops-list").html(`
            <tr>
                <td colspan="8" class="text-center text-danger py-4 fw-bold">
                    Failed to retrieve branch data from localStorage.
                </td>
            </tr>
        `);
        $("#shops-stats-text").text("Error loading statistics.");
    }
}

// Render shop rows (replicating display_shops)
function renderShops(shops) {
    let html = "";
    let totalShops = 0;
    let activeShops = 0;

    if (shops && shops.length > 0) {
        shops.forEach(shop => {
            totalShops++;
            if (shop.status === 'Active') {
                activeShops++;
            }

            const badgeColor = shop.status === 'Active' ? 'bg-success' : 'bg-danger';

            html += `
                <tr>
                    <td class="fw-bold">${shop.shop_id}</td>
                    <td>${shop.shop_name}</td>
                    <td>${shop.location}</td>
                    <td>${shop.manager_name}</td>
                    <td>${shop.phone}</td>
                    <td>${shop.email}</td>
                    <td>
                        <span class="badge ${badgeColor} px-3 py-2 text-uppercase fw-bold" style="font-size: 0.75rem; border-radius: 20px;">
                            ${shop.status}
                        </span>
                    </td>
                    <td class="text-center">
                        <div class="d-flex justify-content-center gap-2">
                            <button class="btn btn-primary btn-sm px-2 py-1 fw-bold" onclick="openEditShopModal(${shop.shop_id})">
                                ✏️ Edit
                            </button>
                            <button class="btn btn-danger btn-sm px-2 py-1 fw-bold" onclick="deleteShop(${shop.shop_id})">
                                🗑️ Delete
                            </button>
                        </div>
                    </td>
                </tr>
            `;
        });
    } else {
        html = `
            <tr>
                <td colspan="8" class="text-center py-4 text-muted">
                    No shops registered in network. Click "+ Add New Shop" to register branch.
                </td>
            </tr>
        `;
    }

    $("#shops-list").html(html);

    // Update Bottom Status Bar (identical calculation to Python display_shops)
    $("#shops-stats-text").html(
        `Total Shops: <strong>${totalShops}</strong> | ` +
        `Active: <span class="text-success fw-bold">${activeShops}</span> | ` +
        `Inactive: <span class="text-danger fw-bold">${totalShops - activeShops}</span>`
    );
}

// Perform real-time filtering search (replicates search_shops logic)
function handleShopSearch(query) {
    try {
        const filtered = LocalDB.getShops(query);
        renderShops(filtered);
    } catch (err) {
        console.error("Shop search failed:", err);
    }
}

// Open Shop Registration Modal
function openAddShopModal() {
    editShopId = null;
    $("#addShopModalLabel").text("➕ Add New Shop");
    $("#shop-alert-placeholder").empty();
    $("#shop-form")[0].reset();
    shopModal.show();
}

// Open Edit Shop Modal
function openEditShopModal(shopId) {
    try {
        const shops = LocalDB.getShops();
        const shop = shops.find(s => s.shop_id === shopId);
        if (!shop) {
            alert("Shop not found");
            return;
        }

        editShopId = shopId;
        $("#addShopModalLabel").text("✏️ Edit Shop");
        $("#shop-alert-placeholder").empty();

        $("#shop-name").val(shop.shop_name);
        $("#shop-location").val(shop.location);
        $("#shop-manager").val(shop.manager_name);
        $("#shop-phone").val(shop.phone);
        $("#shop-email").val(shop.email);
        $("#shop-status").val(shop.status);

        shopModal.show();
    } catch (err) {
        console.error("Failed to load shop details for editing:", err);
    }
}

// Delete Shop
function deleteShop(shopId) {
    if (confirm("Are you sure you want to delete this shop?")) {
        const userId = currentUser ? currentUser.user_id : 1;
        try {
            const response = LocalDB.deleteShop(shopId, userId);
            if (response.success) {
                loadShops();
            } else {
                alert("Failed to delete shop: " + response.error);
            }
        } catch (err) {
            console.error("Error deleting shop:", err);
            alert("Error deleting shop.");
        }
    }
}

// Submit Add/Edit Shop (replicating database INSERT/UPDATE query logic)
function submitAddShop(event) {
    event.preventDefault();
    $("#shop-alert-placeholder").empty();

    const name = $("#shop-name").val().trim();
    const location = $("#shop-location").val().trim();
    const manager = $("#shop-manager").val().trim();
    const phone = $("#shop-phone").val().trim();
    const email = $("#shop-email").val().trim();
    const status = $("#shop-status").val();

    const payload = {
        shop_name: name,
        location: location,
        manager_name: manager,
        phone: phone,
        email: email,
        status: status
    };

    const userId = currentUser ? currentUser.user_id : 1;
    let response;

    if (editShopId) {
        response = LocalDB.updateShop(editShopId, payload, userId);
    } else {
        response = LocalDB.addShop(payload, userId);
    }

    if (response.success) {
        shopModal.hide();
        loadShops();
    } else {
        showShopAlert(response.error);
    }
}

// Render alerts inside Modal
function showShopAlert(message) {
    const alertHtml = `
        <div class="alert alert-danger py-2 small alert-dismissible fade show" role="alert">
            ${message}
            <button type="button" class="btn-close" data-bs-dismiss="alert" aria-label="Close"></button>
        </div>
    `;
    $("#shop-alert-placeholder").html(alertHtml);
}
