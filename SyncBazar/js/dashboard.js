/**
 * SyncBazar Dashboard Client Controllers
 */

// Verify session login
const currentUser = checkAuth();
const shopId = currentUser ? currentUser.user_id : 1; // Map logged-in retailer to their respective shop_id

$(document).ready(function() {
    if (currentUser) {
        loadDashboardStats();
        loadIncomingOrders();
    }
});

// Load stats and activity logs from the database
function loadDashboardStats() {
    try {
        const data = LocalDB.getStats(shopId);
        renderStatsCards(data);
        renderRecentActivity(data.recent_activities);
    } catch (err) {
        console.error("Failed to load dashboard statistics:", err);
        $("#stats-container").html(`
            <div class="alert alert-danger py-2 small" role="alert">
                Failed to sync statistics from Flask backend.
            </div>
        `);
    }
}

// Render dynamic stat card blocks (representing ttk.Treeview layout)
function renderStatsCards(data) {
    const cards = [
        { label: "Total Inventory Value", value: formatCurrency(data.total_value), color: "#27ae60", icon: "fa-sack-dollar" },
        { label: "Total Stock Items", value: data.total_items.toLocaleString(), color: "#3498db", icon: "fa-cubes" },
        { label: "Total Connected Shops", value: data.total_shops.toLocaleString(), color: "#9b59b6", icon: "fa-store" },
        { label: "Low Stock Items", value: data.low_stock.toLocaleString(), color: "#f39c12", icon: "fa-triangle-exclamation" },
        { label: "Out of Stock Lines", value: data.out_of_stock.toLocaleString(), color: "#e74c3c", icon: "fa-ban" }
    ];

    let html = "";
    cards.forEach(card => {
        html += `
            <div class="stat-card-custom d-flex justify-content-between align-items-center mb-3 text-white p-3 rounded-3" style="background-color: ${card.color};">
                <div class="d-flex flex-column">
                    <span class="title small opacity-75" style="text-transform: uppercase; font-size: 0.8rem; font-weight: 600;">${card.label}</span>
                    <span class="value fw-bold mt-1" style="font-size: 1.3rem;">${card.value}</span>
                </div>
                <div class="icon fs-3 opacity-50">
                    <i class="fas ${card.icon}"></i>
                </div>
            </div>
        `;
    });

    $("#stats-container").html(html);
}

// Render recent activity list in sidebar (mimics Tkinter list generator)
function renderRecentActivity(activities) {
    let html = "";
    if (activities && activities.length > 0) {
        const displayedActivities = activities.slice(0, 5);
        displayedActivities.forEach(act => {
            let dateStr = "";
            try {
                const date = new Date(act.timestamp);
                const month = (date.getMonth() + 1).toString().padStart(2, '0');
                const day = date.getDate().toString().padStart(2, '0');
                const hours = date.getHours().toString().padStart(2, '0');
                const mins = date.getMinutes().toString().padStart(2, '0');
                dateStr = `${month}/${day} ${hours}:${mins}`;
            } catch (err) {
                dateStr = act.timestamp ? act.timestamp.substring(5, 16) : 'N/A';
            }

            html += `
                <div class="list-group-item bg-transparent border-0 px-0 d-flex justify-content-between align-items-start py-2">
                    <span class="text-dark me-2" style="line-height: 1.4; font-size: 0.85rem;"><i class="fas fa-angle-right me-1 text-primary"></i> ${act.description}</span>
                    <span class="text-muted text-nowrap font-monospace" style="font-size: 0.72rem;">${dateStr}</span>
                </div>
            `;
        });
    } else {
        html = `<div class="text-muted py-2 small">No recent activity logged</div>`;
    }
    $("#recent-activities-list").html(html);
}

// --- CUSTOMER ORDER DISPATCH & FULFILLMENT CONTROLLERS ---

function loadIncomingOrders() {
    try {
        const userId = currentUser ? currentUser.user_id : 1;
        // Retrieve all orders inside the database
        $.ajax({
            url: '/api/customer/orders?userId=' + userId + '&role=retailer',
            type: 'GET',
            dataType: 'json',
            success: function(orders) {
                renderIncomingOrders(orders);
            },
            error: function() {
                console.error("API error fetching network orders");
            }
        });
    } catch(err) {
        console.error("Orders load failed:", err);
    }
}

function renderIncomingOrders(orders) {
    if (!orders || orders.length === 0) {
        $("#orders-empty-state").removeClass('d-none');
        $("#orders-table-wrapper").addClass('d-none');
        return;
    }

    $("#orders-empty-state").addClass('d-none');
    $("#orders-table-wrapper").removeClass('d-none');

    // Sort descending by order_id (newest orders first)
    orders.sort((a, b) => b.order_id - a.order_id);

    let html = "";
    orders.forEach(o => {
        const dateStr = o.timestamp ? o.timestamp.substring(5, 16).replace('T', ' ') : 'N/A';
        const badgeColor = o.status === 'Pending' ? 'bg-warning text-dark' : (o.status === 'Dispatched' ? 'bg-primary' : 'bg-success');
        
        // Compile item names
        const itemNames = o.items.map(i => `${i.item_name} (x${i.quantity})`).join(', ');

        // Action buttons based on order status
        let actionButtons = "";
        if (o.status === 'Pending') {
            actionButtons = `
                <button class="btn btn-primary btn-xs px-2 py-0 fw-bold" onclick="updateOrderStatus(${o.order_id}, 'Dispatched')">
                    Ship Item
                </button>
            `;
        } else if (o.status === 'Dispatched') {
            actionButtons = `
                <button class="btn btn-success btn-xs px-2 py-0 fw-bold" onclick="updateOrderStatus(${o.order_id}, 'Delivered')">
                    Deliver
                </button>
            `;
        } else {
            actionButtons = `<span class="text-success fw-bold"><i class="fas fa-check-circle"></i> Fulfilled</span>`;
        }

        html += `
            <tr>
                <td class="fw-bold">#${o.order_id}</td>
                <td>${o.username}</td>
                <td class="fw-semibold">${itemNames}</td>
                <td>${o.shipping_address}</td>
                <td class="text-success fw-bold">${formatCurrency(o.total_amount)}</td>
                <td>
                    <span class="badge ${badgeColor} text-uppercase">${o.status}</span>
                </td>
                <td>${actionButtons}</td>
            </tr>
        `;
    });

    $("#retailer-orders-list").html(html);
}

function updateOrderStatus(orderId, newStatus) {
    const userId = currentUser ? currentUser.user_id : 1;
    const response = LocalDB.retailerUpdateOrderStatus(orderId, newStatus, userId);
    
    if (response.success) {
        showToast('Fulfillment', `Order #${orderId} has been successfully updated to '${newStatus}'!`, 'success');
        loadIncomingOrders();
        loadDashboardStats(); // Refresh logs and metrics
    } else {
        showToast('Fulfillment Error', response.error, 'danger');
    }
}
