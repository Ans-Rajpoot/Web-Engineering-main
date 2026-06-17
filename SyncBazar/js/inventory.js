/**
 * SyncBazar Smart Inventory Management Client Controllers
 */

const currentUser = checkAuth();
if (currentUser) {
    if (!currentUser.name) {
        currentUser.name = currentUser.username || currentUser.full_name || "Guest";
    }
    if (!currentUser.id) {
        currentUser.id = currentUser.user_id;
    }
}
let selectedItemId = null;
let inventoryItems = [];
let addModal = null;
let editModal = null;

$(document).ready(function() {
    if (currentUser) {
        // Initialize Bootstrap Modal instances
        addModal = new bootstrap.Modal(document.getElementById('addModal'));
        editModal = new bootstrap.Modal(document.getElementById('editModal'));

        loadInventory();
        updateButtonStates();
    }
});

// Disable / Enable edit & delete buttons based on row selection
function updateButtonStates() {
    if (selectedItemId === null) {
        $("#btn-edit").prop('disabled', true).addClass('opacity-50');
        $("#btn-delete").prop('disabled', true).addClass('opacity-50');
    } else {
        $("#btn-edit").prop('disabled', false).removeClass('opacity-50');
        $("#btn-delete").prop('disabled', false).removeClass('opacity-50');
    }
}

// Fetch inventory list from simulated database
function loadInventory() {
    selectedItemId = null;
    updateButtonStates();

    try {
        console.log("Current Logged In User Session:", currentUser);

        // Fetch all raw items (globalInventory)
        const globalInventory = LocalDB.getItems('', null, null);
        console.log("Raw items loaded from DB before filter:", globalInventory);

        // Ensure the query accurately targets the logged-in user's partition
        let usersOwnProducts = globalInventory;
        if (currentUser && currentUser.role !== 'admin') {
            usersOwnProducts = globalInventory.filter(item => String(item.retailer_id) === String(currentUser.id));
        }
        console.log("Final items after applying the retailer filter:", usersOwnProducts);

        inventoryItems = usersOwnProducts;
        setInventoryRows(usersOwnProducts);
    } catch (err) {
        console.error("Failed to load inventory items:", err);
        $("#inventory-list").html(`
            <tr>
                <td colspan="8" class="text-center text-danger py-4 fw-bold">
                    Failed to retrieve inventory data from localStorage.
                </td>
            </tr>
        `);
        $("#inventory-stats-text").text("Error loading statistics.");
    }
}

// Wrapper function to render inventory rows
function setInventoryRows(rows) {
    renderItems(rows);
}

// Render inventory items in responsive table (replacing ttk.Treeview layout)
function renderItems(items) {
    let html = "";
    let totalItems = 0;
    let totalQuantity = 0;
    let totalValue = 0;

    if (items && items.length > 0) {
        items.forEach(item => {
            totalItems++;
            totalQuantity += item.quantity;
            totalValue += item.total_value;

            // Determine stock status styling classes
            let rowClass = "";
            let badgeClass = "";
            if (item.quantity === 0) {
                rowClass = "row-out-of-stock";
                badgeClass = "badge-out-of-stock";
            } else if (item.quantity < item.reorder_level) {
                rowClass = "row-low-stock";
                badgeClass = "badge-low-stock";
            } else {
                rowClass = "row-in-stock";
                badgeClass = "badge-in-stock";
            }

            html += `
                <tr class="${rowClass}" data-id="${item.item_id}" onclick="selectRow(this)" ondblclick="handleRowDblClick(this)">
                    <td class="fw-bold">${item.item_id}</td>
                    <td>${item.item_name}</td>
                    <td><span class="badge bg-secondary opacity-75">${item.category}</span></td>
                    <td class="fw-semibold">${item.quantity}</td>
                    <td>${formatCurrency(item.unit_price)}</td>
                    <td>${item.location}</td>
                    <td>${item.supplier}</td>
                    <td>
                        <span class="status-badge ${badgeClass}">${item.status}</span>
                    </td>
                </tr>
            `;
        });
    } else {
        html = `
            <tr>
                <td colspan="8" class="text-center py-4 text-muted">
                    No items in inventory. Click "+ Add Item" to register new products.
                </td>
            </tr>
        `;
    }

    $("#inventory-list").html(html);

    // Update Bottom Status Bar (identical calculation to Python display_items)
    $("#inventory-stats-text").html(
        `Total: <strong>${totalItems}</strong> items | ` +
        `Quantity: <strong>${totalQuantity.toLocaleString()}</strong> units | ` +
        `Value: <strong>${formatCurrency(totalValue)}</strong> | ` +
        `Showing <strong>${items.length}</strong> items`
    );
}

// Handle single click row selection
function selectRow(rowElement) {
    const row = $(rowElement);
    if (row.hasClass('table-active')) {
        // Toggle selection off
        row.removeClass('table-active');
        selectedItemId = null;
    } else {
        // Clear active row and select new row
        $("#inventory-list tr").removeClass('table-active');
        row.addClass('table-active');
        selectedItemId = parseInt(row.attr('data-id'));
    }
    updateButtonStates();
}

// Double click opens edit modal (matching double-click treeview bind)
function handleRowDblClick(rowElement) {
    selectedItemId = parseInt($(rowElement).attr('data-id'));
    openEditModal();
}

// Perform real-time filtering search (replicates trace StringVar logic)
function handleSearch(query) {
    selectedItemId = null;
    updateButtonStates();

    try {
        const globalInventory = LocalDB.getItems(query, null, null);
        let usersOwnProducts = globalInventory;
        if (currentUser && currentUser.role !== 'admin') {
            usersOwnProducts = globalInventory.filter(item => String(item.retailer_id) === String(currentUser.id));
        }
        setInventoryRows(usersOwnProducts);
    } catch (err) {
        console.error("Search failed:", err);
    }
}

// Open Add New Item Modal
function openAddModal() {
    $("#add-alert-placeholder").empty();
    $("#add-form")[0].reset();
    addModal.show();
}

// Submit Add Item (replicating validate_numeric & ADD_ITEM query logic)
async function submitAddItem(event) {
    event.preventDefault();
    $("#add-alert-placeholder").empty();

    const name = $("#add-name").val().trim();
    const category = $("#add-category").val().trim() || "General";
    const sku = $("#add-sku").val().trim();
    const quantity = $("#add-quantity").val().trim();
    const price = $("#add-price").val().trim();
    const location = $("#add-location").val().trim() || "Main Store";
    const supplier = $("#add-supplier").val().trim();

    const payload = {
        item_name: name,
        product_name: name, // support both schemas
        category: category,
        sku: sku,
        quantity: Number(quantity),
        unit_price: Number(price),
        price: Number(price), // support both schemas
        supplier: supplier,
        retailer_id: currentUser ? currentUser.id : 1,
        retailer_identity: currentUser ? currentUser.name : "admin",
        location: location
    };

    console.log("Payload being sent to database:", payload);

    const userId = currentUser ? currentUser.id : 1;
    
    // 1. Wait for the data backend confirmation
    const response = await new Promise((resolve) => {
        const res = LocalDB.addItem(payload, userId);
        resolve(res);
    });

    if (response.success) {
        // Reset input fields
        $("#add-form")[0].reset();
        
        // Close Modal safely
        addModal.hide();

        // Fire loadInventory() to rebuild the view from scratch
        loadInventory();
    } else {
        showModalAlert('add', response.error);
    }
}

// Open Edit Item Modal
function openEditModal() {
    if (selectedItemId === null) return;
    
    $("#edit-alert-placeholder").empty();
    
    // Find item details from cached list
    const item = inventoryItems.find(i => i.item_id === selectedItemId);
    if (!item) {
        alert("Failed to find details for selected item.");
        return;
    }

    // Populate form
    $("#edit-id").val(item.item_id);
    $("#edit-name").val(item.item_name);
    $("#edit-category").val(item.category);
    $("#edit-sku").val(item.sku);
    $("#edit-quantity").val(item.quantity);
    $("#edit-price").val(item.unit_price);
    $("#edit-location").val(item.location);
    $("#edit-supplier").val(item.supplier === 'N/A' ? '' : item.supplier);

    editModal.show();
}

// Submit Edit Item (replicating validate_numeric & UPDATE_ITEM logic)
function submitEditItem(event) {
    event.preventDefault();
    $("#edit-alert-placeholder").empty();

    const itemId = $("#edit-id").val();
    const name = $("#edit-name").val().trim();
    const category = $("#edit-category").val().trim() || "General";
    const sku = $("#edit-sku").val().trim();
    const quantity = $("#edit-quantity").val().trim();
    const price = $("#edit-price").val().trim();
    const location = $("#edit-location").val().trim() || "Main Store";
    const supplier = $("#edit-supplier").val().trim();

    const payload = {
        item_name: name,
        category: category,
        sku: sku,
        quantity: quantity,
        unit_price: price,
        location: location,
        supplier: supplier
    };

    const userId = currentUser ? currentUser.id : 1;
    const response = LocalDB.updateItem(itemId, payload, userId);

    if (response.success) {
        editModal.hide();
        loadInventory();
    } else {
        showModalAlert('edit', response.error);
    }
}

// Handle Delete Selected Item
function handleDeleteItem() {
    if (selectedItemId === null) return;

    const item = inventoryItems.find(i => i.item_id === selectedItemId);
    if (!item) return;

    // High fidelity confirmation query
    const message = `Are you sure you want to delete '${item.item_name}'?\n\nThis action cannot be undone.`;
    if (confirm(message)) {
        const userId = currentUser ? currentUser.id : 1;
        const response = LocalDB.deleteItem(selectedItemId, userId);
        if (response.success) {
            loadInventory();
        } else {
            alert(response.error);
        }
    }
}

// Render alerts inside modals
function showModalAlert(prefix, message) {
    const alertHtml = `
        <div class="alert alert-danger py-2 small alert-dismissible fade show" role="alert">
            ${message}
            <button type="button" class="btn-close" data-bs-dismiss="alert" aria-label="Close"></button>
        </div>
    `;
    $(`#${prefix}-alert-placeholder`).html(alertHtml);
}
