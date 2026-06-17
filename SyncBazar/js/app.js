/**
 * SyncBazar Client-Side API Bridge Database Layer & Core Utilities
 * Redirects all data operations to the Python Flask backend REST API.
 * Uses synchronous AJAX calls (async: false) for seamless compatibility.
 */

// --- HAVERSINE GEOLOCATION DISTANCE CALCULATION ---
// Calculates the physical distance in kilometers between two GPS coordinate sets
function calculateHaversineDistance(lat1, lon1, lat2, lon2) {
    const R = 6371; // Earth's radius in kilometers
    const dLat = (lat2 - lat1) * Math.PI / 180;
    const dLon = (lon2 - lon1) * Math.PI / 180;
    const a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
              Math.cos(lat1 * Math.PI / 180) * Math.cos(lat2 * Math.PI / 180) * 
              Math.sin(dLon / 2) * Math.sin(dLon / 2);
    const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    return R * c; // Distance in km
}

class LocalStorageDatabase {
    constructor() {}

    // --- AUTHENTICATION API ---
    
    authenticateUser(username, password) {
        let result = { success: false, error: 'Network error occurred' };
        $.ajax({
            url: '/api/login',
            type: 'POST',
            contentType: 'application/json',
            data: JSON.stringify({ username: username, password: password }),
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function(xhr) {
                if (xhr.responseJSON && xhr.responseJSON.error) {
                    result = { success: false, error: xhr.responseJSON.error };
                } else {
                    result = { success: false, error: 'Invalid username or password' };
                }
            }
        });
        return result;
    }

    registerUser(userData) {
        let result = { success: false, error: 'Network error occurred' };
        $.ajax({
            url: '/api/register',
            type: 'POST',
            contentType: 'application/json',
            data: JSON.stringify(userData),
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function(xhr) {
                if (xhr.responseJSON && xhr.responseJSON.error) {
                    result = { success: false, error: xhr.responseJSON.error };
                } else {
                    result = { success: false, error: 'Registration failed' };
                }
            }
        });
        return result;
    }

    // --- DASHBOARD STATISTICS API (B2B RETAILER) ---
    
    getStats(shopId = 1) {
        let result = null;
        $.ajax({
            url: '/api/stats',
            type: 'GET',
            data: { shopId: shopId },
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function() {
                console.error("API error fetching dashboard statistics");
            }
        });
        return result;
    }

    // --- ITEMS CRUD API ---
    
    getItems(searchQuery = '', shopId = null, retailerId = null) {
        let result = [];
        const data = { searchQuery: searchQuery };
        if (shopId !== null && shopId !== undefined) data.shopId = shopId;
        if (retailerId !== null && retailerId !== undefined) data.retailerId = retailerId;
        $.ajax({
            url: '/api/items',
            type: 'GET',
            data: data,
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function() {
                console.error("API error fetching items");
            }
        });
        return result;
    }

    getShopItems(shopId) {
        let result = [];
        $.ajax({
            url: '/api/items',
            type: 'GET',
            data: { shopId: shopId },
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function() {
                console.error("API error fetching target shop items");
            }
        });
        return result;
    }

    addItem(itemData, userId, shopId = 1) {
        let result = { success: false, error: 'Network error occurred' };
        $.ajax({
            url: '/api/items?userId=' + userId + '&shopId=' + shopId,
            type: 'POST',
            contentType: 'application/json',
            data: JSON.stringify(itemData),
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function(xhr) {
                if (xhr.responseJSON && xhr.responseJSON.error) {
                    result = { success: false, error: xhr.responseJSON.error };
                } else {
                    result = { success: false, error: 'Failed to add item' };
                }
            }
        });
        return result;
    }

    updateItem(itemId, itemData, userId) {
        let result = { success: false, error: 'Network error occurred' };
        $.ajax({
            url: '/api/items/' + itemId + '?userId=' + userId,
            type: 'PUT',
            contentType: 'application/json',
            data: JSON.stringify(itemData),
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function(xhr) {
                if (xhr.responseJSON && xhr.responseJSON.error) {
                    result = { success: false, error: xhr.responseJSON.error };
                } else {
                    result = { success: false, error: 'Failed to update item' };
                }
            }
        });
        return result;
    }

    deleteItem(itemId, userId) {
        let result = { success: false, error: 'Network error occurred' };
        $.ajax({
            url: '/api/items/' + itemId + '?userId=' + userId,
            type: 'DELETE',
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function(xhr) {
                if (xhr.responseJSON && xhr.responseJSON.error) {
                    result = { success: false, error: xhr.responseJSON.error };
                } else {
                    result = { success: false, error: 'Failed to delete item' };
                }
            }
        });
        return result;
    }

    // --- SHOPS NETWORK CRUD API ---
    
    getShops(searchQuery = '') {
        let result = [];
        $.ajax({
            url: '/api/shops',
            type: 'GET',
            data: { searchQuery: searchQuery },
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function() {
                console.error("API error fetching shops");
            }
        });
        return result;
    }

    addShop(shopData, userId) {
        let result = { success: false, error: 'Network error occurred' };
        $.ajax({
            url: '/api/shops?userId=' + userId,
            type: 'POST',
            contentType: 'application/json',
            data: JSON.stringify(shopData),
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function(xhr) {
                if (xhr.responseJSON && xhr.responseJSON.error) {
                    result = { success: false, error: xhr.responseJSON.error };
                } else {
                    result = { success: false, error: 'Failed to add shop' };
                }
            }
        });
        return result;
    }

    updateShop(shopId, shopData, userId) {
        let result = { success: false, error: 'Network error occurred' };
        $.ajax({
            url: '/api/shops/' + shopId + '?userId=' + userId,
            type: 'PUT',
            contentType: 'application/json',
            data: JSON.stringify(shopData),
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function(xhr) {
                if (xhr.responseJSON && xhr.responseJSON.error) {
                    result = { success: false, error: xhr.responseJSON.error };
                } else {
                    result = { success: false, error: 'Failed to update shop' };
                }
            }
        });
        return result;
    }

    deleteShop(shopId, userId) {
        let result = { success: false, error: 'Network error occurred' };
        $.ajax({
            url: '/api/shops/' + shopId + '?userId=' + userId,
            type: 'DELETE',
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function(xhr) {
                if (xhr.responseJSON && xhr.responseJSON.error) {
                    result = { success: false, error: xhr.responseJSON.error };
                } else {
                    result = { success: false, error: 'Failed to delete shop' };
                }
            }
        });
        return result;
    }

    // --- B2C CUSTOMER API BINDINGS ---

    customerGetProducts() {
        let result = [];
        $.ajax({
            url: '/api/customer/products',
            type: 'GET',
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function() {
                console.error("API error fetching customer catalog products");
            }
        });
        return result;
    }

    customerCreateOrder(orderData) {
        let result = { success: false, error: 'Network error occurred' };
        $.ajax({
            url: '/api/customer/orders',
            type: 'POST',
            contentType: 'application/json',
            data: JSON.stringify(orderData),
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function(xhr) {
                if (xhr.responseJSON && xhr.responseJSON.error) {
                    result = { success: false, error: xhr.responseJSON.error };
                } else {
                    result = { success: false, error: 'Failed to create order' };
                }
            }
        });
        return result;
    }

    customerGetOrders(userId, role = 'customer') {
        let result = [];
        $.ajax({
            url: '/api/customer/orders',
            type: 'GET',
            data: { userId: userId, role: role },
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function() {
                console.error("API error fetching orders history");
            }
        });
        return result;
    }

    // --- B2B RETAILER SHARING API BINDINGS ---

    retailerGetRequests(shopId = null, role = null) {
        let result = [];
        const data = {};
        if (shopId !== null && shopId !== undefined) data.shopId = shopId;
        if (role !== null && role !== undefined) data.role = role;
        $.ajax({
            url: '/api/retailer/requests',
            type: 'GET',
            data: data,
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function() {
                console.error("API error fetching B2B requests");
            }
        });
        return result;
    }

    retailerCreateRequest(requestData, userId) {
        let result = { success: false, error: 'Network error occurred' };
        $.ajax({
            url: '/api/retailer/requests?userId=' + userId,
            type: 'POST',
            contentType: 'application/json',
            data: JSON.stringify(requestData),
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function(xhr) {
                if (xhr.responseJSON && xhr.responseJSON.error) {
                    result = { success: false, error: xhr.responseJSON.error };
                } else {
                    result = { success: false, error: 'Failed to create stock request' };
                }
            }
        });
        return result;
    }

    retailerHandleRequest(reqId, status, userId) {
        let result = { success: false, error: 'Network error' };
        $.ajax({
            url: '/api/retailer/requests/' + reqId + '?userId=' + userId,
            type: 'PUT',
            contentType: 'application/json',
            data: JSON.stringify({ status: status }),
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function(xhr) {
                if (xhr.responseJSON && xhr.responseJSON.error) {
                    result = { success: false, error: xhr.responseJSON.error };
                } else {
                    result = { success: false, error: 'Failed to update stock request' };
                }
            }
        });
        return result;
    }

    retailerUpdateOrderStatus(orderId, status, userId) {
        let result = { success: false, error: 'Network error' };
        $.ajax({
            url: '/api/customer/orders/' + orderId + '?userId=' + userId,
            type: 'PUT',
            contentType: 'application/json',
            data: JSON.stringify({ status: status }),
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function(xhr) {
                if (xhr.responseJSON && xhr.responseJSON.error) {
                    result = { success: false, error: xhr.responseJSON.error };
                } else {
                    result = { success: false, error: 'Failed to update order status' };
                }
            }
        });
        return result;
    }

    retailerGetChats() {
        let result = [];
        $.ajax({
            url: '/api/retailer/chats',
            type: 'GET',
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function() {
                console.error("API error fetching chats");
            }
        });
        return result;
    }

    retailerPostChat(chatData) {
        let result = { success: false, error: 'Network error' };
        $.ajax({
            url: '/api/retailer/chats',
            type: 'POST',
            contentType: 'application/json',
            data: JSON.stringify(chatData),
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function() {
                console.error("API error posting B2B chat message");
            }
        });
        return result;
    }

    // --- SUPER ADMIN CLIENT APIs ---

    adminGetUsers() {
        let result = [];
        $.ajax({
            url: '/api/admin/users',
            type: 'GET',
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function() {
                console.error("API error fetching platform users directory");
            }
        });
        return result;
    }

    adminUpdateUser(userId, userData) {
        let result = { success: false, error: 'Network error' };
        $.ajax({
            url: '/api/admin/users/' + userId,
            type: 'PUT',
            contentType: 'application/json',
            data: JSON.stringify(userData),
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function(xhr) {
                if (xhr.responseJSON && xhr.responseJSON.error) {
                    result = { success: false, error: xhr.responseJSON.error };
                } else {
                    result = { success: false, error: 'Failed to update user profile' };
                }
            }
        });
        return result;
    }

    adminDeleteUser(userId) {
        let result = { success: false, error: 'Network error' };
        $.ajax({
            url: '/api/admin/users/' + userId,
            type: 'DELETE',
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function(xhr) {
                if (xhr.responseJSON && xhr.responseJSON.error) {
                    result = { success: false, error: xhr.responseJSON.error };
                } else {
                    result = { success: false, error: 'Failed to delete user account' };
                }
            }
        });
        return result;
    }

    adminGetSettings() {
        let result = null;
        $.ajax({
            url: '/api/admin/settings',
            type: 'GET',
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function() {
                console.error("API error getting platform settings");
            }
        });
        return result;
    }

    adminSaveSettings(settingsData) {
        let result = { success: false, error: 'Network error' };
        $.ajax({
            url: '/api/admin/settings',
            type: 'POST',
            contentType: 'application/json',
            data: JSON.stringify(settingsData),
            async: false,
            dataType: 'json',
            success: function(response) {
                result = response;
            },
            error: function() {
                console.error("API error saving platform settings");
            }
        });
        return result;
    }

    addActivityLog(type, description, userId, itemId = null, qtyChanged = null) {}
}

const LocalDB = new LocalStorageDatabase();

// --- LIGHT/DARK THEME TOGGLE PERSISTENCE ---

function initAppTheme() {
    const savedTheme = localStorage.getItem('syncbazar_theme') || 'light';
    applyTheme(savedTheme);
}

function applyTheme(theme) {
    if (theme === 'dark') {
        $('body').addClass('dark-mode');
        localStorage.setItem('syncbazar_theme', 'dark');
        $("#theme-toggle-btn").html("☀️ Light Mode");
    } else {
        $('body').removeClass('dark-mode');
        localStorage.setItem('syncbazar_theme', 'light');
        $("#theme-toggle-btn").html("🌙 Dark Mode");
    }
}

function toggleTheme() {
    const current = localStorage.getItem('syncbazar_theme') || 'light';
    applyTheme(current === 'light' ? 'dark' : 'light');
}

// --- ENTERPRISE TOAST NOTIFICATIONS HELPER ---

function showToast(title, message, type = 'success') {
    let toastContainer = $("#toast-container-custom");
    if (!toastContainer.length) {
        $("body").append('<div id="toast-container-custom" style="position: fixed; top: 20px; right: 20px; z-index: 9999;"></div>');
        toastContainer = $("#toast-container-custom");
    }

    const toastId = 'toast-' + Date.now();
    const bgColor = type === 'success' ? 'bg-success' : (type === 'danger' ? 'bg-danger' : 'bg-warning');
    
    const toastHtml = `
        <div id="${toastId}" class="toast align-items-center text-white ${bgColor} border-0 shadow mb-2" role="alert" aria-live="assertive" aria-atomic="true">
            <div class="d-flex">
                <div class="toast-body">
                    <strong>${title}:</strong> ${message}
                </div>
                <button type="button" class="btn-close btn-close-white me-2 m-auto" data-bs-dismiss="toast" aria-label="Close"></button>
            </div>
        </div>
    `;

    toastContainer.append(toastHtml);
    const toastElement = new bootstrap.Toast(document.getElementById(toastId), { delay: 3500 });
    toastElement.show();

    // Clean up toast element
    setTimeout(() => {
        $(`#${toastId}`).remove();
    }, 4000);
}

// --- CORE COMMON AUTH & HELPERS ---

function formatCurrency(amount) {
    if (amount === null || amount === undefined || isNaN(amount)) {
        return "Rs. 0.00";
    }
    return "Rs. " + parseFloat(amount).toLocaleString('en-US', {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2
    });
}

function handleLogin(event) {
    event.preventDefault();
    
    const username = $("#username").val().trim();
    const password = $("#password").val();
    
    if (!username || !password) {
        showAlert('danger', 'Please enter both username and password.');
        return;
    }

    $("#login-btn").prop('disabled', true).text('Logging in...');

    const response = LocalDB.authenticateUser(username, password);
    
    setTimeout(() => {
        $("#login-btn").prop('disabled', false).text('Login');
        if (response.success) {
            sessionStorage.setItem('user', JSON.stringify(response.user));
            showAlert('success', `Welcome, ${response.user.full_name}! Redirecting...`);
            
            setTimeout(() => {
                // Role-based authentication redirection
                const role = response.user.role || 'customer';
                if (role.toLowerCase() === 'admin') {
                    window.location.href = '/html/admin_dashboard.html';
                } else if (role.toLowerCase() === 'customer') {
                    window.location.href = '/html/customer_dashboard.html';
                } else {
                    window.location.href = '/html/dashboard.html';
                }
            }, 800);
        } else {
            showAlert('danger', response.error);
        }
    }, 400);
}

function handleSignUp(event) {
    event.preventDefault();
    $("#alert-placeholder").empty();

    const fullName = $("#fullname").val().trim();
    const username = $("#username").val().trim();
    const password = $("#password").val();
    const role = $("#role").val();

    if (!fullName || !username || !password) {
        showAlert('danger', 'Please fill out all fields.');
        return;
    }

    $("#signup-btn").prop('disabled', true).text('Registering...');

    const payload = {
        full_name: fullName,
        username: username,
        password: password,
        role: role
    };

    const response = LocalDB.registerUser(payload);

    setTimeout(() => {
        $("#signup-btn").prop('disabled', false).text('Register Account');
        if (response.success) {
            showAlert('success', 'Account registered successfully! Redirecting to login...');
            setTimeout(() => {
                window.location.href = '/html/login.html';
            }, 1200);
        } else {
            showAlert('danger', response.error || 'Registration failed.');
        }
    }, 400);
}

function showAlert(type, message) {
    const alertHtml = `
        <div class="alert alert-${type} alert-dismissible fade show" role="alert">
            ${message}
            <button type="button" class="btn-close" data-bs-dismiss="alert" aria-label="Close"></button>
        </div>
    `;
    $("#alert-placeholder").html(alertHtml);
}

function checkAuth() {
    const userStr = sessionStorage.getItem('user');
    if (!userStr) {
        window.location.href = '/html/login.html';
        return null;
    }
    const user = JSON.parse(userStr);
    
    // RBAC Security Route Protection
    const pathName = window.location.pathname;
    if (pathName.includes('admin_dashboard.html') && user.role !== 'admin') {
        // Block unauthorized access to Super Admin dashboard
        if (user.role === 'customer') {
            window.location.href = '/html/customer_dashboard.html';
        } else {
            window.location.href = '/html/dashboard.html';
        }
        return null;
    }
    
    $(document).ready(function() {
        if ($("#nav-user-info").length) {
            $("#nav-user-info").text(`Welcome, ${user.full_name} (${user.role.toUpperCase()})`);
        }
        initAppTheme();
    });
    return user;
}

function performLogout() {
    if (confirm("Are you sure you want to logout?")) {
        sessionStorage.clear();
        localStorage.removeItem('syncbazar_unreads');
        localStorage.removeItem('syncbazar_chat_event');
        localStorage.removeItem('syncbazar_request_event');
        window.location.href = '/html/login.html';
    }
}

// Toggle password visibility helper
function togglePasswordVisibility(inputId, toggleBtnId) {
    $(document).ready(function() {
        $(`#${toggleBtnId}`).on('click', function() {
            const passwordField = $(`#${inputId}`);
            const fieldType = passwordField.attr('type') === 'password' ? 'text' : 'password';
            passwordField.attr('type', fieldType);
            
            // Toggle eye icon
            const icon = $(this).find('i');
            if (icon.length) {
                if (fieldType === 'text') {
                    icon.removeClass('fa-eye').addClass('fa-eye-slash');
                } else {
                    icon.removeClass('fa-eye-slash').addClass('fa-eye');
                }
            } else {
                $(this).text(fieldType === 'text' ? 'Hide' : 'Show');
            }
        });
    });
}
