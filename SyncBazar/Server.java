import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Server {

    private static final String BASE_DIR = new File(System.getProperty("user.dir"), "SyncBazar").getAbsolutePath();
    private static final int PORT = 5000;

    public static void main(String[] args) throws IOException {
        // Initialize databases if missing
        initDatabases();

        // Create Java HTTP Server
        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);

        // Fallback root context for serving everything (static and API)
        server.createContext("/", new FallbackHandler());

        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());

        System.out.println("--------------------------------------------------");
        System.out.println("Starting SyncBazar Java Backend Server on http://localhost:" + PORT);
        System.out.println("BASE_DIR: " + BASE_DIR);
        System.out.println("--------------------------------------------------");

        server.start();
    }

    private static void initDatabases() {
        // Seed users.json if empty or missing
        List<Object> users = loadJsonArray("users.json");
        if (users.isEmpty()) {
            List<Object> seedUsers = new ArrayList<>();
            Map<String, Object> admin = new LinkedHashMap<>();
            admin.put("user_id", 1);
            admin.put("username", "superadmin");
            admin.put("password", "admin123");
            admin.put("full_name", "Platform Super Administrator");
            admin.put("role", "admin");
            admin.put("status", "Active");

            Map<String, Object> staff = new LinkedHashMap<>();
            staff.put("user_id", 2);
            staff.put("username", "admin");
            staff.put("password", "admin123");
            staff.put("full_name", "Administrator");
            staff.put("role", "retailer");
            staff.put("status", "Active");

            seedUsers.add(admin);
            seedUsers.add(staff);
            saveJson("users.json", seedUsers);
            System.out.println("[DB INIT] Seeded default users.json database.");
        } else {
            // Ensure superadmin exists and status: Active exists on everyone
            boolean modified = false;
            boolean hasSuperAdmin = false;
            long maxId = 0;
            for (Object obj : users) {
                if (obj instanceof Map) {
                    Map<String, Object> u = (Map<String, Object>) obj;
                    long uid = getLong(u.get("user_id"), 0);
                    if (uid > maxId) maxId = uid;
                    if ("superadmin".equals(u.get("username"))) {
                        hasSuperAdmin = true;
                    }
                    if (!u.containsKey("status")) {
                        u.put("status", "Active");
                        modified = true;
                    }
                }
            }
            if (!hasSuperAdmin) {
                Map<String, Object> superadmin = new LinkedHashMap<>();
                superadmin.put("user_id", (int) (maxId + 1));
                superadmin.put("username", "superadmin");
                superadmin.put("password", "admin123");
                superadmin.put("full_name", "Platform Super Administrator");
                superadmin.put("role", "admin");
                superadmin.put("status", "Active");
                users.add(0, superadmin);
                modified = true;
            }
            if (modified) {
                saveJson("users.json", users);
            }
        }

        // Seed other blank db structures
        loadJsonArray("items.json");
        loadJsonArray("shops.json");
        loadJsonArray("activities.json");
        loadJsonArray("orders.json");
        loadJsonArray("network_requests.json");
        loadJsonArray("chats.json");
        loadJsonObject("settings.json", new LinkedHashMap<>());
    }

    // --- FALLBACK STATIC & API ROUTING HANDLER ---
    private static class FallbackHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            // Apply CORS headers globally
            exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
            exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
            exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");

            // Handle CORS preflight options
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(204, -1);
                return;
            }

            String path = exchange.getRequestURI().getPath();
            String method = exchange.getRequestMethod();

            try {
                // Route static assets
                if (path.equals("/")) {
                    exchange.getResponseHeaders().set("Location", "/html/login.html");
                    exchange.sendResponseHeaders(302, -1);
                    return;
                }

                if (path.startsWith("/html/") || path.startsWith("/js/") || path.startsWith("/css/") || path.startsWith("/json/")) {
                    serveStaticFile(exchange, path);
                    return;
                }

                // Route REST APIs
                if (path.startsWith("/api/")) {
                    handleRestApi(exchange, path, method);
                    return;
                }

                // If nothing matches
                sendErrorResponse(exchange, 404, "Endpoint Not Found");
            } catch (Exception e) {
                e.printStackTrace();
                sendErrorResponse(exchange, 500, "Internal Server Error: " + e.getMessage());
            }
        }
    }

    private static void serveStaticFile(HttpExchange exchange, String relativePath) throws IOException {
        // Prevent path traversal escape
        if (relativePath.contains("..")) {
            sendErrorResponse(exchange, 400, "Bad Request");
            return;
        }

        File file = new File(BASE_DIR, relativePath);
        if (!file.exists() || file.isDirectory()) {
            sendErrorResponse(exchange, 404, "File Not Found");
            return;
        }

        String mime = getMimeType(relativePath);
        exchange.getResponseHeaders().set("Content-Type", mime);

        byte[] bytes = Files.readAllBytes(file.toPath());
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static String getMimeType(String path) {
        if (path.endsWith(".html")) return "text/html; charset=UTF-8";
        if (path.endsWith(".js")) return "application/javascript; charset=UTF-8";
        if (path.endsWith(".css")) return "text/css; charset=UTF-8";
        if (path.endsWith(".json")) return "application/json; charset=UTF-8";
        if (path.endsWith(".png")) return "image/png";
        if (path.endsWith(".jpg") || path.endsWith(".jpeg")) return "image/jpeg";
        if (path.endsWith(".gif")) return "image/gif";
        return "application/octet-stream";
    }

    // --- REST API OVERALL ROUTER ---
    private static void handleRestApi(HttpExchange exchange, String path, String method) throws IOException {
        String query = exchange.getRequestURI().getRawQuery();
        Map<String, String> queryParams = parseQueryParams(query);
        String body = readBody(exchange);

        System.out.println(String.format("[API REQUEST] %s %s", method, path));

        // 1. LOGIN API
        if ("/api/login".equals(path) && "POST".equalsIgnoreCase(method)) {
            Map<String, Object> req = (Map<String, Object>) Json.parse(body);
            String username = getString(req.get("username"), "").trim();
            String password = getString(req.get("password"), "");

            List<Object> users = loadJsonArray("users.json");
            Map<String, Object> matchedUser = null;
            for (Object obj : users) {
                Map<String, Object> u = (Map<String, Object>) obj;
                if (username.equalsIgnoreCase(getString(u.get("username"), "")) && password.equals(u.get("password"))) {
                    matchedUser = u;
                    break;
                }
            }

            if (matchedUser != null) {
                if ("Suspended".equalsIgnoreCase(getString(matchedUser.get("status"), "Active"))) {
                    System.out.println("[LOGIN BLOCKED] Suspended user '" + username + "' tried to log in.");
                    Map<String, Object> errorRes = new LinkedHashMap<>();
                    errorRes.put("success", false);
                    errorRes.put("error", "Your account has been suspended");
                    sendJsonResponse(exchange, 403, Json.stringify(errorRes));
                    return;
                }

                int userId = getInt(matchedUser.get("user_id"), 1);
                addActivityLog("Login", "User '" + username + "' logged in via Web Interface", userId, null, null);
                System.out.println("[LOGIN SUCCESS] Authenticated user '" + username + "'");

                Map<String, Object> userRes = new LinkedHashMap<>();
                userRes.put("user_id", userId);
                userRes.put("username", matchedUser.get("username"));
                userRes.put("full_name", matchedUser.get("full_name"));
                userRes.put("role", getString(matchedUser.get("role"), "customer"));
                userRes.put("status", getString(matchedUser.get("status"), "Active"));

                Map<String, Object> successRes = new LinkedHashMap<>();
                successRes.put("success", true);
                successRes.put("user", userRes);

                sendJsonResponse(exchange, 200, Json.stringify(successRes));
            } else {
                System.out.println("[LOGIN FAILURE] Failed login for username: '" + username + "'");
                Map<String, Object> errorRes = new LinkedHashMap<>();
                errorRes.put("success", false);
                errorRes.put("error", "Invalid username or password");
                sendJsonResponse(exchange, 401, Json.stringify(errorRes));
            }
            return;
        }

        // 2. REGISTER API
        if ("/api/register".equals(path) && "POST".equalsIgnoreCase(method)) {
            Map<String, Object> req = (Map<String, Object>) Json.parse(body);
            String username = getString(req.get("username"), "").trim().toLowerCase();
            String password = getString(req.get("password"), "");
            String fullName = getString(req.get("full_name"), "").trim();
            String role = getString(req.get("role"), "customer").trim().toLowerCase();

            if (username.isEmpty() || password.isEmpty() || fullName.isEmpty()) {
                sendErrorResponse(exchange, 400, "All fields are required");
                return;
            }

            if (!"customer".equals(role) && !"retailer".equals(role)) {
                Map<String, Object> errorRes = new LinkedHashMap<>();
                errorRes.put("success", false);
                errorRes.put("error", "Registration is limited to Customer and Retailer roles");
                sendJsonResponse(exchange, 400, Json.stringify(errorRes));
                return;
            }

            List<Object> users = loadJsonArray("users.json");
            for (Object obj : users) {
                Map<String, Object> u = (Map<String, Object>) obj;
                if (username.equalsIgnoreCase(getString(u.get("username"), ""))) {
                    Map<String, Object> errorRes = new LinkedHashMap<>();
                    errorRes.put("success", false);
                    errorRes.put("error", "Username is already taken");
                    sendJsonResponse(exchange, 400, Json.stringify(errorRes));
                    return;
                }
            }

            long maxId = 0;
            for (Object obj : users) {
                maxId = Math.max(maxId, getLong(((Map<?, ?>) obj).get("user_id"), 0));
            }
            int nextId = (int) (maxId + 1);

            Map<String, Object> newUser = new LinkedHashMap<>();
            newUser.put("user_id", nextId);
            newUser.put("username", username);
            newUser.put("password", password);
            newUser.put("full_name", fullName);
            newUser.put("role", role);
            newUser.put("status", "Active");

            users.add(newUser);
            saveJson("users.json", users);

            addActivityLog("Register", "Registered new user account '" + username + "' (Role: " + role + ")", nextId, null, null);
            System.out.println("[REGISTER] Successfully registered: '" + username + "'");

            Map<String, Object> successRes = new LinkedHashMap<>();
            successRes.put("success", true);
            sendJsonResponse(exchange, 200, Json.stringify(successRes));
            return;
        }

        // 3. STATS API
        if ("/api/stats".equals(path) && "GET".equalsIgnoreCase(method)) {
            String shopIdStr = queryParams.get("shopId");
            
            List<Object> items = loadJsonArray("items.json");
            List<Object> shops = loadJsonArray("shops.json");
            List<Object> activities = loadJsonArray("activities.json");
            List<Object> orders = loadJsonArray("orders.json");

            if (shopIdStr != null && !shopIdStr.trim().isEmpty() && !shopIdStr.equals("null")) {
                int shopId = getInt(shopIdStr, 1);
                List<Object> filteredItems = new ArrayList<>();
                for (Object obj : items) {
                    Map<String, Object> itm = (Map<String, Object>) obj;
                    if (getInt(itm.get("shop_id"), 1) == shopId) {
                        filteredItems.add(itm);
                    }
                }
                items = filteredItems;
            }

            double totalValue = 0.0;
            int lowStock = 0;
            int outOfStock = 0;

            for (Object obj : items) {
                Map<String, Object> itm = (Map<String, Object>) obj;
                int qty = getInt(itm.get("quantity"), 0);
                double price = getDouble(itm.get("unit_price"), 0.0);
                int reorder = getInt(itm.get("reorder_level"), 10);

                totalValue += qty * price;
                if (qty == 0) outOfStock++;
                else if (qty < reorder) lowStock++;
            }

            // Sort activities desc
            List<Object> sortedActivities = new ArrayList<>(activities);
            sortedActivities.sort((a, b) -> {
                String t1 = getString(((Map<?, ?>) a).get("timestamp"), "");
                String t2 = getString(((Map<?, ?>) b).get("timestamp"), "");
                return t2.compareTo(t1);
            });
            List<Object> recentActivities = sortedActivities.subList(0, Math.min(6, sortedActivities.size()));

            Map<String, Object> stats = new LinkedHashMap<>();
            stats.put("total_items", items.size());
            stats.put("total_shops", shops.size());
            stats.put("total_value", totalValue);
            stats.put("low_stock", lowStock);
            stats.put("out_of_stock", outOfStock);
            stats.put("recent_activities", recentActivities);
            stats.put("total_orders", orders.size());

            sendJsonResponse(exchange, 200, Json.stringify(stats));
            return;
        }

        // 4. ITEMS GET & POST API
        if ("/api/items".equals(path)) {
            if ("GET".equalsIgnoreCase(method)) {
                String search = queryParams.getOrDefault("searchQuery", "").trim().toLowerCase();
                String shopIdStr = queryParams.get("shopId");
                String retailerIdStr = queryParams.get("retailerId");

                List<Object> items = loadJsonArray("items.json");
                List<Object> shops = loadJsonArray("shops.json");
                List<Object> formatted = new ArrayList<>();

                for (Object obj : items) {
                    Map<String, Object> itm = (Map<String, Object>) obj;
                    int shopId = getInt(itm.get("shop_id"), 1);
                    int itemRetailerId = itm.containsKey("retailer_id") ? getInt(itm.get("retailer_id"), 1) : getRetailerIdForShop(shopId);

                    if (shopIdStr != null && !shopIdStr.trim().isEmpty() && !shopIdStr.equals("null") && getInt(shopIdStr, 1) != shopId) {
                        continue;
                    }

                    if (retailerIdStr != null && !retailerIdStr.trim().isEmpty() && !retailerIdStr.equals("null") && getInt(retailerIdStr, 1) != itemRetailerId) {
                        continue;
                    }

                    int qty = getInt(itm.get("quantity"), 0);
                    double price = getDouble(itm.get("unit_price"), 0.0);
                    int reorder = getInt(itm.get("reorder_level"), 10);

                    Map<String, Object> shop = null;
                    for (Object sObj : shops) {
                        Map<String, Object> s = (Map<String, Object>) sObj;
                        if (getInt(s.get("shop_id"), 1) == shopId) {
                            shop = s;
                            break;
                        }
                    }
                    String shopName = shop != null ? getString(shop.get("shop_name"), "") : "Main Store";

                    Map<String, Object> fmt = new LinkedHashMap<>();
                    fmt.put("item_id", itm.get("item_id"));
                    fmt.put("item_name", itm.get("item_name"));
                    fmt.put("category", getString(itm.get("category"), "General"));
                    fmt.put("sku", getString(itm.get("sku"), ""));
                    fmt.put("quantity", qty);
                    fmt.put("reorder_level", reorder);
                    fmt.put("unit_price", price);
                    fmt.put("location", getString(itm.get("location"), "Main Store"));
                    fmt.put("supplier", getString(itm.get("supplier"), "N/A"));
                    fmt.put("total_value", qty * price);
                    fmt.put("status", qty == 0 ? "Out of Stock" : (qty < reorder ? "Low Stock" : "In Stock"));
                    fmt.put("shop_id", shopId);
                    fmt.put("shop_name", shopName);
                    fmt.put("retailer_id", itemRetailerId);

                    String retailerIdentity = itm.containsKey("retailer_identity") ? getString(itm.get("retailer_identity"), "") : "";
                    if (retailerIdentity.isEmpty()) {
                        List<Object> users = loadJsonArray("users.json");
                        for (Object uObj : users) {
                            Map<String, Object> u = (Map<String, Object>) uObj;
                            if (getInt(u.get("user_id"), 0) == itemRetailerId) {
                                retailerIdentity = getString(u.get("username"), "");
                                break;
                            }
                        }
                    }
                    fmt.put("retailer_identity", retailerIdentity);

                    // Search filtering
                    if (search.isEmpty() || 
                        getString(fmt.get("item_name"), "").toLowerCase().contains(search) ||
                        getString(fmt.get("category"), "").toLowerCase().contains(search) ||
                        getString(fmt.get("sku"), "").toLowerCase().contains(search) ||
                        getString(fmt.get("supplier"), "").toLowerCase().contains(search)) {
                        formatted.add(fmt);
                    }
                }

                sendJsonResponse(exchange, 200, Json.stringify(formatted));
            } else if ("POST".equalsIgnoreCase(method)) {
                int userId = getInt(queryParams.get("userId"), 1);
                int shopId = getInt(queryParams.get("shopId"), 1);
                if (shopId == 1 || !queryParams.containsKey("shopId")) {
                    shopId = getShopIdForRetailer(userId);
                }

                Map<String, Object> req = (Map<String, Object>) Json.parse(body);
                String itemName = getString(req.get("item_name"), getString(req.get("product_name"), "")).trim();
                if (itemName.isEmpty()) {
                    Map<String, Object> errorRes = new LinkedHashMap<>();
                    errorRes.put("success", false);
                    errorRes.put("error", "Item name is required");
                    sendJsonResponse(exchange, 400, Json.stringify(errorRes));
                    return;
                }

                int quantity = getInt(req.get("quantity"), 0);
                double price = getDouble(req.get("unit_price"), getDouble(req.get("price"), 0.0));
                if (quantity < 0 || price < 0) {
                    Map<String, Object> errorRes = new LinkedHashMap<>();
                    errorRes.put("success", false);
                    errorRes.put("error", "Quantity and Price must be valid positive numbers");
                    sendJsonResponse(exchange, 400, Json.stringify(errorRes));
                    return;
                }

                List<Object> items = loadJsonArray("items.json");
                long maxId = 0;
                for (Object obj : items) {
                    maxId = Math.max(maxId, getLong(((Map<?, ?>) obj).get("item_id"), 0));
                }
                int nextId = (int) (maxId + 1);

                Map<String, Object> newItem = new LinkedHashMap<>();
                newItem.put("item_id", nextId);
                newItem.put("item_name", itemName);
                newItem.put("category", getString(req.get("category"), "General").trim());
                newItem.put("sku", getString(req.get("sku"), "").trim());
                newItem.put("quantity", quantity);
                newItem.put("reorder_level", 10);
                newItem.put("unit_price", price);
                newItem.put("location", getString(req.get("location"), "Main Store").trim());
                newItem.put("supplier", getString(req.get("supplier"), "N/A").trim());
                newItem.put("shop_id", shopId);
                newItem.put("retailer_id", userId);
                
                String retailerIdentity = getString(req.get("retailer_identity"), "");
                if (retailerIdentity.isEmpty()) {
                    List<Object> users = loadJsonArray("users.json");
                    for (Object uObj : users) {
                        Map<String, Object> u = (Map<String, Object>) uObj;
                        if (getInt(u.get("user_id"), 0) == userId) {
                            retailerIdentity = getString(u.get("username"), "");
                            break;
                        }
                    }
                }
                newItem.put("retailer_identity", retailerIdentity);
                
                newItem.put("created_at", Instant.now().toString());

                items.add(newItem);
                saveJson("items.json", items);

                addActivityLog("Add Item", "Added new item '" + itemName + "' with quantity " + quantity, userId, nextId, quantity);

                Map<String, Object> successRes = new LinkedHashMap<>();
                successRes.put("success", true);
                sendJsonResponse(exchange, 200, Json.stringify(successRes));
            }
            return;
        }

        // 5. ITEM PUT & DELETE (WITH PARAMETERIZED ID IN URL)
        Pattern itemPattern = Pattern.compile("^/api/items/(\\d+)$");
        Matcher itemMatcher = itemPattern.matcher(path);
        if (itemMatcher.matches()) {
            int itemId = Integer.parseInt(itemMatcher.group(1));
            int userId = getInt(queryParams.get("userId"), 1);

            List<Object> items = loadJsonArray("items.json");
            int foundIndex = -1;
            Map<String, Object> matchedItem = null;
            for (int i = 0; i < items.size(); i++) {
                Map<String, Object> itm = (Map<String, Object>) items.get(i);
                if (getInt(itm.get("item_id"), 0) == itemId) {
                    foundIndex = i;
                    matchedItem = itm;
                    break;
                }
            }

            if (foundIndex == -1) {
                sendErrorResponse(exchange, 404, "Item not found");
                return;
            }

            if ("PUT".equalsIgnoreCase(method)) {
                Map<String, Object> req = (Map<String, Object>) Json.parse(body);
                if (!matchedItem.containsKey("retailer_id")) {
                    int itemShopId = getInt(matchedItem.get("shop_id"), 1);
                    matchedItem.put("retailer_id", getRetailerIdForShop(itemShopId));
                }
                String itemName = getString(req.get("item_name"), "").trim();
                if (itemName.isEmpty()) {
                    Map<String, Object> errorRes = new LinkedHashMap<>();
                    errorRes.put("success", false);
                    errorRes.put("error", "Item name is required");
                    sendJsonResponse(exchange, 400, Json.stringify(errorRes));
                    return;
                }

                int quantity = getInt(req.get("quantity"), 0);
                double price = getDouble(req.get("unit_price"), 0.0);
                if (quantity < 0 || price < 0) {
                    Map<String, Object> errorRes = new LinkedHashMap<>();
                    errorRes.put("success", false);
                    errorRes.put("error", "Quantity and Price must be valid positive numbers");
                    sendJsonResponse(exchange, 400, Json.stringify(errorRes));
                    return;
                }

                int oldQty = getInt(matchedItem.get("quantity"), 0);

                matchedItem.put("item_name", itemName);
                matchedItem.put("category", getString(req.get("category"), "General").trim());
                matchedItem.put("sku", getString(req.get("sku"), "").trim());
                matchedItem.put("quantity", quantity);
                matchedItem.put("unit_price", price);
                matchedItem.put("location", getString(req.get("location"), "Main Store").trim());
                matchedItem.put("supplier", getString(req.get("supplier"), "N/A").trim());
                if (req.containsKey("retailer_identity")) {
                    matchedItem.put("retailer_identity", req.get("retailer_identity"));
                }
                matchedItem.put("updated_at", Instant.now().toString());

                saveJson("items.json", items);

                int qtyDiff = quantity - oldQty;
                addActivityLog("Update Item", "Updated item '" + itemName + "' (Qty changed: " + oldQty + " -> " + quantity + ")", userId, itemId, qtyDiff);

                Map<String, Object> successRes = new LinkedHashMap<>();
                successRes.put("success", true);
                sendJsonResponse(exchange, 200, Json.stringify(successRes));
            } else if ("DELETE".equalsIgnoreCase(method)) {
                String itemName = getString(matchedItem.get("item_name"), "Unknown");
                items.remove(foundIndex);
                saveJson("items.json", items);

                addActivityLog("Delete Item", "Deleted item '" + itemName + "' (ID: " + itemId + ")", userId, itemId, null);

                Map<String, Object> successRes = new LinkedHashMap<>();
                successRes.put("success", true);
                sendJsonResponse(exchange, 200, Json.stringify(successRes));
            }
            return;
        }

        // 6. SHOPS GET & POST
        if ("/api/shops".equals(path)) {
            if ("GET".equalsIgnoreCase(method)) {
                String search = queryParams.getOrDefault("searchQuery", "").trim().toLowerCase();
                List<Object> shops = loadJsonArray("shops.json");
                List<Object> filtered = new ArrayList<>();

                for (Object obj : shops) {
                    Map<String, Object> shop = (Map<String, Object>) obj;
                    if (search.isEmpty() ||
                        getString(shop.get("shop_name"), "").toLowerCase().contains(search) ||
                        getString(shop.get("location"), "").toLowerCase().contains(search) ||
                        getString(shop.get("manager_name"), "").toLowerCase().contains(search)) {
                        filtered.add(shop);
                    }
                }
                sendJsonResponse(exchange, 200, Json.stringify(filtered));
            } else if ("POST".equalsIgnoreCase(method)) {
                int userId = getInt(queryParams.get("userId"), 1);
                Map<String, Object> req = (Map<String, Object>) Json.parse(body);

                String shopName = getString(req.get("shop_name"), "").trim();
                if (shopName.isEmpty()) {
                    Map<String, Object> errorRes = new LinkedHashMap<>();
                    errorRes.put("success", false);
                    errorRes.put("error", "Shop name is required");
                    sendJsonResponse(exchange, 400, Json.stringify(errorRes));
                    return;
                }

                List<Object> shops = loadJsonArray("shops.json");
                long maxId = 0;
                for (Object obj : shops) {
                    maxId = Math.max(maxId, getLong(((Map<?, ?>) obj).get("shop_id"), 0));
                }
                int nextId = (int) (maxId + 1);

                Map<String, Object> newShop = new LinkedHashMap<>();
                newShop.put("shop_id", nextId);
                newShop.put("shop_name", shopName);
                newShop.put("location", getString(req.get("location"), "Not specified").trim());
                newShop.put("manager_name", getString(req.get("manager_name"), "Not assigned").trim());
                newShop.put("phone", getString(req.get("phone"), "N/A").trim());
                newShop.put("email", getString(req.get("email"), "N/A").trim());
                newShop.put("status", getString(req.get("status"), "Active").trim());
                newShop.put("latitude", getDouble(req.get("latitude"), 24.8607));
                newShop.put("longitude", getDouble(req.get("longitude"), 67.0011));
                newShop.put("created_at", Instant.now().toString());

                shops.add(newShop);
                saveJson("shops.json", shops);

                addActivityLog("Add Shop", "Registered new shop '" + shopName + "'", userId, null, null);

                Map<String, Object> successRes = new LinkedHashMap<>();
                successRes.put("success", true);
                sendJsonResponse(exchange, 200, Json.stringify(successRes));
            }
            return;
        }

        // 6B. SHOPS PUT & DELETE (WITH PARAMETERIZED ID IN URL)
        Pattern shopPattern = Pattern.compile("^/api/shops/(\\d+)$");
        Matcher shopMatcher = shopPattern.matcher(path);
        if (shopMatcher.matches()) {
            int shopId = Integer.parseInt(shopMatcher.group(1));
            int userId = getInt(queryParams.get("userId"), 1);

            List<Object> shops = loadJsonArray("shops.json");
            int foundIndex = -1;
            Map<String, Object> matchedShop = null;
            for (int i = 0; i < shops.size(); i++) {
                Map<String, Object> s = (Map<String, Object>) shops.get(i);
                if (getInt(s.get("shop_id"), 0) == shopId) {
                    foundIndex = i;
                    matchedShop = s;
                    break;
                }
            }

            if (foundIndex == -1) {
                sendErrorResponse(exchange, 404, "Shop not found");
                return;
            }

            if ("PUT".equalsIgnoreCase(method)) {
                Map<String, Object> req = (Map<String, Object>) Json.parse(body);
                String shopName = getString(req.get("shop_name"), "").trim();
                if (shopName.isEmpty()) {
                    Map<String, Object> errorRes = new LinkedHashMap<>();
                    errorRes.put("success", false);
                    errorRes.put("error", "Shop name is required");
                    sendJsonResponse(exchange, 400, Json.stringify(errorRes));
                    return;
                }

                matchedShop.put("shop_name", shopName);
                matchedShop.put("location", getString(req.get("location"), "Not specified").trim());
                matchedShop.put("manager_name", getString(req.get("manager_name"), "Not assigned").trim());
                matchedShop.put("phone", getString(req.get("phone"), "N/A").trim());
                matchedShop.put("email", getString(req.get("email"), "N/A").trim());
                matchedShop.put("status", getString(req.get("status"), "Active").trim());
                if (req.containsKey("latitude")) matchedShop.put("latitude", getDouble(req.get("latitude"), 24.8607));
                if (req.containsKey("longitude")) matchedShop.put("longitude", getDouble(req.get("longitude"), 67.0011));
                matchedShop.put("updated_at", Instant.now().toString());

                saveJson("shops.json", shops);

                addActivityLog("Update Shop", "Updated shop '" + shopName + "' (ID: " + shopId + ")", userId, null, null);

                Map<String, Object> successRes = new LinkedHashMap<>();
                successRes.put("success", true);
                sendJsonResponse(exchange, 200, Json.stringify(successRes));
            } else if ("DELETE".equalsIgnoreCase(method)) {
                String shopName = getString(matchedShop.get("shop_name"), "Unknown");
                shops.remove(foundIndex);
                saveJson("shops.json", shops);

                addActivityLog("Delete Shop", "Deleted shop '" + shopName + "' (ID: " + shopId + ")", userId, null, null);

                Map<String, Object> successRes = new LinkedHashMap<>();
                successRes.put("success", true);
                sendJsonResponse(exchange, 200, Json.stringify(successRes));
            }
            return;
        }

        // 7. ACTIVITIES GET
        if ("/api/activities".equals(path) && "GET".equalsIgnoreCase(method)) {
            List<Object> activities = loadJsonArray("activities.json");
            sendJsonResponse(exchange, 200, Json.stringify(activities));
            return;
        }

        // 8. B2C CUSTOMER PRODUCTS
        if ("/api/customer/products".equals(path) && "GET".equalsIgnoreCase(method)) {
            List<Object> items = loadJsonArray("items.json");
            List<Object> shops = loadJsonArray("shops.json");
            List<Object> populated = new ArrayList<>();

            for (Object obj : items) {
                Map<String, Object> itm = (Map<String, Object>) obj;
                int shopId = getInt(itm.get("shop_id"), 1);

                Map<String, Object> shop = null;
                for (Object sObj : shops) {
                    Map<String, Object> s = (Map<String, Object>) sObj;
                    if (getInt(s.get("shop_id"), 1) == shopId) {
                        shop = s;
                        break;
                    }
                }

                Map<String, Object> shopInfo = new LinkedHashMap<>();
                if (shop != null) {
                    shopInfo.put("shop_id", shop.get("shop_id"));
                    shopInfo.put("shop_name", shop.get("shop_name"));
                    shopInfo.put("location", shop.get("location"));
                    shopInfo.put("latitude", shop.get("latitude"));
                    shopInfo.put("longitude", shop.get("longitude"));
                    shopInfo.put("status", shop.get("status"));
                } else {
                    shopInfo.put("shop_id", 1);
                    shopInfo.put("shop_name", "Main Store (Saddar Central)");
                    shopInfo.put("location", "Saddar, Karachi");
                    shopInfo.put("latitude", 24.8607);
                    shopInfo.put("longitude", 67.0011);
                    shopInfo.put("status", "Active");
                }

                int qty = getInt(itm.get("quantity"), 0);
                double price = getDouble(itm.get("unit_price"), 0.0);
                int reorder = getInt(itm.get("reorder_level"), 10);

                Map<String, Object> fmt = new LinkedHashMap<>();
                fmt.put("item_id", itm.get("item_id"));
                fmt.put("item_name", itm.get("item_name"));
                fmt.put("category", getString(itm.get("category"), "General"));
                fmt.put("sku", getString(itm.get("sku"), ""));
                fmt.put("quantity", qty);
                fmt.put("reorder_level", reorder);
                fmt.put("unit_price", price);
                fmt.put("location", getString(itm.get("location"), "Main Store"));
                fmt.put("supplier", getString(itm.get("supplier"), "N/A"));
                fmt.put("total_value", qty * price);
                fmt.put("status", qty == 0 ? "Out of Stock" : (qty < reorder ? "Low Stock" : "In Stock"));
                fmt.put("shop", shopInfo);

                populated.add(fmt);
            }

            sendJsonResponse(exchange, 200, Json.stringify(populated));
            return;
        }

        // 9. B2C CUSTOMER ORDERS (GET & POST)
        if ("/api/customer/orders".equals(path)) {
            if ("POST".equalsIgnoreCase(method)) {
                Map<String, Object> req = (Map<String, Object>) Json.parse(body);
                int userId = getInt(req.get("user_id"), 1);
                String username = getString(req.get("username"), "Guest");
                List<Object> orderItems = (List<Object>) req.get("items");
                double totalAmount = getDouble(req.get("total_amount"), 0.0);
                String shipping = getString(req.get("shipping_address"), "").trim();
                String payment = getString(req.get("payment_method"), "Cash on Delivery").trim();

                if (orderItems == null || orderItems.isEmpty()) {
                    Map<String, Object> errorRes = new LinkedHashMap<>();
                    errorRes.put("success", false);
                    errorRes.put("error", "No items in the order");
                    sendJsonResponse(exchange, 400, Json.stringify(errorRes));
                    return;
                }

                List<Object> orders = loadJsonArray("orders.json");
                long maxId = 0;
                for (Object obj : orders) {
                    maxId = Math.max(maxId, getLong(((Map<?, ?>) obj).get("order_id"), 0));
                }
                int nextId = (int) (maxId + 1);

                Map<String, Object> newOrder = new LinkedHashMap<>();
                newOrder.put("order_id", nextId);
                newOrder.put("user_id", userId);
                newOrder.put("username", username);
                newOrder.put("items", orderItems);
                newOrder.put("total_amount", totalAmount);
                newOrder.put("shipping_address", shipping);
                newOrder.put("payment_method", payment);
                newOrder.put("status", "Pending");
                newOrder.put("timestamp", Instant.now().toString());

                orders.add(newOrder);
                saveJson("orders.json", orders);

                // Decrement stock in items.json
                List<Object> items = loadJsonArray("items.json");
                for (Object ordObj : orderItems) {
                    Map<String, Object> ordItm = (Map<String, Object>) ordObj;
                    int itemId = getInt(ordItm.get("item_id"), 0);
                    int ordQty = getInt(ordItm.get("quantity"), 0);

                    for (Object itmObj : items) {
                        Map<String, Object> dbItm = (Map<String, Object>) itmObj;
                        if (getInt(dbItm.get("item_id"), 0) == itemId) {
                            int currentQty = getInt(dbItm.get("quantity"), 0);
                            dbItm.put("quantity", Math.max(0, currentQty - ordQty));
                            break;
                        }
                    }
                }
                saveJson("items.json", items);

                addActivityLog("Order Created", "Customer '" + username + "' placed Order #" + nextId + " for Rs. " + String.format("%,.2f", totalAmount), userId, null, null);

                Map<String, Object> successRes = new LinkedHashMap<>();
                successRes.put("success", true);
                successRes.put("order_id", nextId);
                sendJsonResponse(exchange, 200, Json.stringify(successRes));
            } else if ("GET".equalsIgnoreCase(method)) {
                int userId = getInt(queryParams.get("userId"), 1);
                String role = getString(queryParams.get("role"), "customer").trim().toLowerCase();

                List<Object> orders = loadJsonArray("orders.json");
                if ("retailer".equals(role) || "admin".equals(role)) {
                    sendJsonResponse(exchange, 200, Json.stringify(orders));
                } else {
                    List<Object> userOrders = new ArrayList<>();
                    for (Object obj : orders) {
                        Map<String, Object> ord = (Map<String, Object>) obj;
                        if (getInt(ord.get("user_id"), 0) == userId) {
                            userOrders.add(ord);
                        }
                    }
                    sendJsonResponse(exchange, 200, Json.stringify(userOrders));
                }
            }
            return;
        }

        // 10. CUSTOMER ORDERS PUT DISPATCH STATUS
        Pattern orderPattern = Pattern.compile("^/api/customer/orders/(\\d+)$");
        Matcher orderMatcher = orderPattern.matcher(path);
        if (orderMatcher.matches()) {
            int orderId = Integer.parseInt(orderMatcher.group(1));
            int userId = getInt(queryParams.get("userId"), 1);

            if ("PUT".equalsIgnoreCase(method)) {
                Map<String, Object> req = (Map<String, Object>) Json.parse(body);
                String status = getString(req.get("status"), "Pending").trim();

                List<Object> orders = loadJsonArray("orders.json");
                Map<String, Object> matchedOrder = null;
                for (Object obj : orders) {
                    Map<String, Object> ord = (Map<String, Object>) obj;
                    if (getInt(ord.get("order_id"), 0) == orderId) {
                        matchedOrder = ord;
                        break;
                    }
                }

                if (matchedOrder == null) {
                    sendErrorResponse(exchange, 404, "Order not found");
                    return;
                }

                String oldStatus = getString(matchedOrder.get("status"), "Pending");
                matchedOrder.put("status", status);
                saveJson("orders.json", orders);

                addActivityLog("Order Status", "Order #" + orderId + " dispatch updated: " + oldStatus + " -> " + status, userId, null, null);

                Map<String, Object> successRes = new LinkedHashMap<>();
                successRes.put("success", true);
                sendJsonResponse(exchange, 200, Json.stringify(successRes));
            }
            return;
        }

        // 11. B2B RETAILER REQUESTS
        if ("/api/retailer/requests".equals(path)) {
            if ("GET".equalsIgnoreCase(method)) {
                String shopIdStr = queryParams.get("shopId");
                String role = getString(queryParams.get("role"), "").trim().toLowerCase();
                List<Object> reqs = loadJsonArray("network_requests.json");
                List<Object> shops = loadJsonArray("shops.json");
                List<Object> populatedReqs = new ArrayList<>();

                for (Object obj : reqs) {
                    Map<String, Object> r = (Map<String, Object>) obj;
                    int fromShop = getInt(r.get("from_shop_id"), 1);
                    int toShop = getInt(r.get("to_shop_id"), 1);

                    String fromShopName = "Shop #" + fromShop;
                    String toShopName = "Shop #" + toShop;
                    String fromRetailer = "Retailer";
                    String toRetailer = "Retailer Store";

                    for (Object sObj : shops) {
                        Map<String, Object> s = (Map<String, Object>) sObj;
                        int sId = getInt(s.get("shop_id"), 0);
                        if (sId == fromShop) {
                            fromShopName = getString(s.get("shop_name"), "");
                            fromRetailer = getString(s.get("manager_name"), "");
                        }
                        if (sId == toShop) {
                            toShopName = getString(s.get("shop_name"), "");
                            toRetailer = getString(s.get("shop_name"), "");
                        }
                    }

                    Map<String, Object> copy = new LinkedHashMap<>(r);
                    copy.put("from_shop_name", fromShopName);
                    copy.put("to_shop_name", toShopName);
                    copy.put("from_retailer", fromRetailer);
                    copy.put("to_retailer", toRetailer);
                    copy.put("product", getString(r.get("item_name"), ""));
                    copy.put("code", "REQ-" + r.get("request_id"));

                    populatedReqs.add(copy);
                }

                if ("admin".equals(role) || shopIdStr == null || shopIdStr.trim().isEmpty() || shopIdStr.equals("null")) {
                    sendJsonResponse(exchange, 200, Json.stringify(populatedReqs));
                } else {
                    int shopId = getInt(shopIdStr, 1);
                    List<Object> filtered = new ArrayList<>();
                    for (Object obj : populatedReqs) {
                        Map<String, Object> r = (Map<String, Object>) obj;
                        if (getInt(r.get("from_shop_id"), 0) == shopId || getInt(r.get("to_shop_id"), 0) == shopId) {
                            filtered.add(r);
                        }
                    }
                    sendJsonResponse(exchange, 200, Json.stringify(filtered));
                }
            } else if ("POST".equalsIgnoreCase(method)) {
                int userId = getInt(queryParams.get("userId"), 1);
                Map<String, Object> req = (Map<String, Object>) Json.parse(body);

                int fromShop = getInt(req.get("from_shop_id"), 1);
                int toShop = getInt(req.get("to_shop_id"), 1);
                int itemId = getInt(req.get("item_id"), 1);
                int quantity = getInt(req.get("quantity"), 0);

                if (quantity <= 0) {
                    Map<String, Object> errorRes = new LinkedHashMap<>();
                    errorRes.put("success", false);
                    errorRes.put("error", "Quantity must be greater than zero");
                    sendJsonResponse(exchange, 400, Json.stringify(errorRes));
                    return;
                }

                List<Object> items = loadJsonArray("items.json");
                String itemName = "Product";
                for (Object obj : items) {
                    Map<String, Object> itm = (Map<String, Object>) obj;
                    if (getInt(itm.get("item_id"), 0) == itemId) {
                        itemName = getString(itm.get("item_name"), "Product");
                        break;
                    }
                }

                List<Object> reqs = loadJsonArray("network_requests.json");
                long maxId = 0;
                for (Object obj : reqs) {
                    maxId = Math.max(maxId, getLong(((Map<?, ?>) obj).get("request_id"), 0));
                }
                int nextId = (int) (maxId + 1);

                Map<String, Object> newReq = new LinkedHashMap<>();
                newReq.put("request_id", nextId);
                newReq.put("from_shop_id", fromShop);
                newReq.put("to_shop_id", toShop);
                newReq.put("item_id", itemId);
                newReq.put("item_name", itemName);
                newReq.put("quantity", quantity);
                newReq.put("status", "Pending");
                newReq.put("timestamp", Instant.now().toString());

                reqs.add(newReq);
                saveJson("network_requests.json", reqs);

                addActivityLog("B2B Request", "Shop #" + fromShop + " requested " + quantity + " units of '" + itemName + "' from Shop #" + toShop, userId, null, null);

                Map<String, Object> successRes = new LinkedHashMap<>();
                successRes.put("success", true);
                sendJsonResponse(exchange, 200, Json.stringify(successRes));
            }
            return;
        }

        // 12. RETAILER HANDLE REQUEST (PUT ACCEPT/REJECT)
        Pattern reqPattern = Pattern.compile("^/api/retailer/requests/(\\d+)$");
        Matcher reqMatcher = reqPattern.matcher(path);
        if (reqMatcher.matches()) {
            int reqId = Integer.parseInt(reqMatcher.group(1));
            int userId = getInt(queryParams.get("userId"), 1);

            if ("PUT".equalsIgnoreCase(method)) {
                Map<String, Object> reqBody = (Map<String, Object>) Json.parse(body);
                String status = getString(reqBody.get("status"), "Pending").trim();

                List<Object> reqs = loadJsonArray("network_requests.json");
                Map<String, Object> matchedReq = null;
                for (Object obj : reqs) {
                    Map<String, Object> r = (Map<String, Object>) obj;
                    if (getInt(r.get("request_id"), 0) == reqId) {
                        matchedReq = r;
                        break;
                    }
                }

                if (matchedReq == null) {
                    sendErrorResponse(exchange, 404, "Request not found");
                    return;
                }

                if (!"Pending".equals(getString(matchedReq.get("status"), ""))) {
                    Map<String, Object> errorRes = new LinkedHashMap<>();
                    errorRes.put("success", false);
                    errorRes.put("error", "Request already processed");
                    sendJsonResponse(exchange, 400, Json.stringify(errorRes));
                    return;
                }

                int fromShop = getInt(matchedReq.get("from_shop_id"), 1);
                int toShop = getInt(matchedReq.get("to_shop_id"), 1);
                int quantity = getInt(matchedReq.get("quantity"), 0);
                String itemName = getString(matchedReq.get("item_name"), "");

                if ("Approved".equals(status)) {
                    List<Object> items = loadJsonArray("items.json");
                    Map<String, Object> providerItem = null;
                    for (Object obj : items) {
                        Map<String, Object> itm = (Map<String, Object>) obj;
                        if (itemName.equals(getString(itm.get("item_name"), "")) && getInt(itm.get("shop_id"), 0) == toShop) {
                            providerItem = itm;
                            break;
                        }
                    }

                    if (providerItem == null || getInt(providerItem.get("quantity"), 0) < quantity) {
                        Map<String, Object> errorRes = new LinkedHashMap<>();
                        errorRes.put("success", false);
                        errorRes.put("error", "Insufficient stock in providing retailer");
                        sendJsonResponse(exchange, 400, Json.stringify(errorRes));
                        return;
                    }

                    // Decrement provider stock
                    int providerQty = getInt(providerItem.get("quantity"), 0);
                    providerItem.put("quantity", providerQty - quantity);

                    // Increment receiver stock
                    Map<String, Object> receiverItem = null;
                    for (Object obj : items) {
                        Map<String, Object> itm = (Map<String, Object>) obj;
                        if (itemName.equals(getString(itm.get("item_name"), "")) && getInt(itm.get("shop_id"), 0) == fromShop) {
                            receiverItem = itm;
                            break;
                        }
                    }

                    if (receiverItem != null) {
                        int receiverQty = getInt(receiverItem.get("quantity"), 0);
                        receiverItem.put("quantity", receiverQty + quantity);
                    } else {
                        // Create item for receiver shop
                        long maxId = 0;
                        for (Object obj : items) {
                            maxId = Math.max(maxId, getLong(((Map<?, ?>) obj).get("item_id"), 0));
                        }
                        int nextItemId = (int) (maxId + 1);

                        Map<String, Object> newItem = new LinkedHashMap<>();
                        newItem.put("item_id", nextItemId);
                        newItem.put("item_name", itemName);
                        newItem.put("category", getString(providerItem.get("category"), "General"));
                        newItem.put("sku", getString(providerItem.get("sku"), ""));
                        newItem.put("quantity", quantity);
                        newItem.put("reorder_level", getInt(providerItem.get("reorder_level"), 10));
                        newItem.put("unit_price", getDouble(providerItem.get("unit_price"), 0.0));
                        newItem.put("location", getString(providerItem.get("location"), "Main Store"));
                        newItem.put("supplier", getString(providerItem.get("supplier"), "N/A"));
                        newItem.put("shop_id", fromShop);
                        newItem.put("retailer_id", getRetailerIdForShop(fromShop));
                        newItem.put("created_at", Instant.now().toString());

                        items.add(newItem);
                    }

                    saveJson("items.json", items);
                }

                matchedReq.put("status", status);
                saveJson("network_requests.json", reqs);

                addActivityLog("B2B Transfer", "Stock transfer Request #" + reqId + " was " + status, userId, null, null);

                Map<String, Object> successRes = new LinkedHashMap<>();
                successRes.put("success", true);
                sendJsonResponse(exchange, 200, Json.stringify(successRes));
            }
            return;
        }

        // 13. RETAILER CHATS GET & POST
        if ("/api/retailer/chats".equals(path)) {
            if ("GET".equalsIgnoreCase(method)) {
                List<Object> chats = loadJsonArray("chats.json");
                sendJsonResponse(exchange, 200, Json.stringify(chats));
            } else if ("POST".equalsIgnoreCase(method)) {
                Map<String, Object> req = (Map<String, Object>) Json.parse(body);
                String sender = getString(req.get("sender"), "Retailer").trim();
                String receiver = getString(req.get("receiver"), "Retailer").trim();
                String message = getString(req.get("message"), "").trim();

                if (message.isEmpty()) {
                    Map<String, Object> errorRes = new LinkedHashMap<>();
                    errorRes.put("success", false);
                    errorRes.put("error", "Message is empty");
                    sendJsonResponse(exchange, 400, Json.stringify(errorRes));
                    return;
                }

                List<Object> chats = loadJsonArray("chats.json");
                Map<String, Object> newMsg = new LinkedHashMap<>();
                newMsg.put("sender", sender);
                newMsg.put("receiver", receiver);
                newMsg.put("message", message);
                newMsg.put("timestamp", Instant.now().toString());

                chats.add(newMsg);
                saveJson("chats.json", chats);

                Map<String, Object> successRes = new LinkedHashMap<>();
                successRes.put("success", true);
                sendJsonResponse(exchange, 200, Json.stringify(successRes));
            }
            return;
        }

        // 14. ADMIN GET USERS
        if ("/api/admin/users".equals(path) && "GET".equalsIgnoreCase(method)) {
            List<Object> users = loadJsonArray("users.json");
            sendJsonResponse(exchange, 200, Json.stringify(users));
            return;
        }

        // 15. ADMIN USER PUT & DELETE
        Pattern adminUserPattern = Pattern.compile("^/api/admin/users/(\\d+)$");
        Matcher adminUserMatcher = adminUserPattern.matcher(path);
        if (adminUserMatcher.matches()) {
            int targetUserId = Integer.parseInt(adminUserMatcher.group(1));

            List<Object> users = loadJsonArray("users.json");
            int foundIndex = -1;
            Map<String, Object> matchedUser = null;
            for (int i = 0; i < users.size(); i++) {
                Map<String, Object> u = (Map<String, Object>) users.get(i);
                if (getInt(u.get("user_id"), 0) == targetUserId) {
                    foundIndex = i;
                    matchedUser = u;
                    break;
                }
            }

            if (foundIndex == -1) {
                sendErrorResponse(exchange, 404, "User not found");
                return;
            }

            if ("PUT".equalsIgnoreCase(method)) {
                Map<String, Object> req = (Map<String, Object>) Json.parse(body);
                String username = getString(matchedUser.get("username"), "");

                if ("superadmin".equals(username)) {
                    String reqStatus = getString(req.get("status"), "Active");
                    String reqRole = getString(req.get("role"), "admin");
                    if ("Suspended".equalsIgnoreCase(reqStatus) || !"admin".equalsIgnoreCase(reqRole)) {
                        Map<String, Object> errorRes = new LinkedHashMap<>();
                        errorRes.put("success", false);
                        errorRes.put("error", "Cannot suspend or change role of the Super Admin account");
                        sendJsonResponse(exchange, 400, Json.stringify(errorRes));
                        return;
                    }
                }

                matchedUser.put("full_name", getString(req.get("full_name"), getString(matchedUser.get("full_name"), "")).trim());
                if (req.containsKey("password") && !getString(req.get("password"), "").isEmpty()) {
                    matchedUser.put("password", getString(req.get("password"), ""));
                }
                matchedUser.put("role", getString(req.get("role"), getString(matchedUser.get("role"), "customer")).trim().toLowerCase());
                matchedUser.put("status", getString(req.get("status"), getString(matchedUser.get("status"), "Active")).trim());

                saveJson("users.json", users);

                addActivityLog("Admin Update User", "Admin updated details for user '" + username + "'", 1, null, null);

                Map<String, Object> successRes = new LinkedHashMap<>();
                successRes.put("success", true);
                sendJsonResponse(exchange, 200, Json.stringify(successRes));
            } else if ("DELETE".equalsIgnoreCase(method)) {
                String username = getString(matchedUser.get("username"), "");
                if ("superadmin".equals(username)) {
                    Map<String, Object> errorRes = new LinkedHashMap<>();
                    errorRes.put("success", false);
                    errorRes.put("error", "Cannot delete the Super Admin account");
                    sendJsonResponse(exchange, 400, Json.stringify(errorRes));
                    return;
                }

                users.remove(foundIndex);
                saveJson("users.json", users);

                addActivityLog("Admin Delete User", "Admin deleted user '" + username + "'", 1, null, null);

                Map<String, Object> successRes = new LinkedHashMap<>();
                successRes.put("success", true);
                sendJsonResponse(exchange, 200, Json.stringify(successRes));
            }
            return;
        }

        // 16. ADMIN GET & POST SETTINGS
        if ("/api/admin/settings".equals(path)) {
            if ("GET".equalsIgnoreCase(method)) {
                Map<String, Object> settings = loadJsonObject("settings.json", null);
                if (settings == null || settings.isEmpty()) {
                    settings = new LinkedHashMap<>();
                    settings.put("maintenance_mode", false);
                    settings.put("auto_approve_b2b", false);
                    settings.put("enable_notifications", true);
                }
                sendJsonResponse(exchange, 200, Json.stringify(settings));
            } else if ("POST".equalsIgnoreCase(method)) {
                Map<String, Object> req = (Map<String, Object>) Json.parse(body);

                Map<String, Object> settings = new LinkedHashMap<>();
                settings.put("maintenance_mode", getBoolean(req.get("maintenance_mode"), false));
                settings.put("auto_approve_b2b", getBoolean(req.get("auto_approve_b2b"), false));
                settings.put("enable_notifications", getBoolean(req.get("enable_notifications"), true));

                saveJson("settings.json", settings);

                Map<String, Object> successRes = new LinkedHashMap<>();
                successRes.put("success", true);
                sendJsonResponse(exchange, 200, Json.stringify(successRes));
            }
            return;
        }

        // Catch all
        sendErrorResponse(exchange, 404, "Endpoint Not Found");
    }

    // --- JSON DATABASE HELPER LOGIC ---

    private static List<Object> loadJsonArray(String filename) {
        Object parsed = loadJsonObjectOrArray(filename, new ArrayList<>());
        if (parsed instanceof List) {
            return (List<Object>) parsed;
        }
        return new ArrayList<>();
    }

    private static Map<String, Object> loadJsonObject(String filename, Map<String, Object> defaultObj) {
        Object parsed = loadJsonObjectOrArray(filename, defaultObj);
        if (parsed instanceof Map) {
            return (Map<String, Object>) parsed;
        }
        return defaultObj != null ? defaultObj : new LinkedHashMap<>();
    }

    private static Object loadJsonObjectOrArray(String filename, Object defaultObj) {
        File file = new File(BASE_DIR + "/json", filename);
        if (!file.exists()) {
            file.getParentFile().mkdirs();
            try {
                Files.writeString(file.toPath(), Json.stringify(defaultObj));
            } catch (IOException e) {
                e.printStackTrace();
            }
            return defaultObj;
        }

        try {
            String content = Files.readString(file.toPath(), StandardCharsets.UTF_8).trim();
            if (content.isEmpty()) return defaultObj;
            return Json.parse(content);
        } catch (Exception e) {
            System.err.println("Error reading " + filename + ": " + e.getMessage());
            return defaultObj;
        }
    }

    private static void saveJson(String filename, Object data) {
        File file = new File(BASE_DIR + "/json", filename);
        file.getParentFile().mkdirs();
        try {
            Files.writeString(file.toPath(), Json.stringify(data), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("Error saving " + filename + ": " + e.getMessage());
        }
    }

    private static void addActivityLog(String activityType, String description, int userId, Integer itemId, Integer qtyChanged) {
        List<Object> activities = loadJsonArray("activities.json");
        Map<String, Object> log = new LinkedHashMap<>();
        log.put("description", description);
        log.put("timestamp", Instant.now().toString());
        log.put("activity_type", activityType);
        log.put("user_id", userId);
        log.put("item_id", itemId);
        log.put("quantity_changed", qtyChanged);

        activities.add(log);
        saveJson("activities.json", activities);
    }

    private static int getRetailerIdForShop(int shopId) {
        List<Object> shops = loadJsonArray("shops.json");
        String managerName = null;
        for (Object obj : shops) {
            Map<String, Object> s = (Map<String, Object>) obj;
            if (getInt(s.get("shop_id"), 0) == shopId) {
                managerName = getString(s.get("manager_name"), "");
                break;
            }
        }
        if (managerName == null || managerName.isEmpty()) {
            return 1; // default to admin
        }
        
        List<Object> users = loadJsonArray("users.json");
        for (Object obj : users) {
            Map<String, Object> u = (Map<String, Object>) obj;
            String username = getString(u.get("username"), "");
            String fullName = getString(u.get("full_name"), "");
            if (username.equalsIgnoreCase(managerName) || fullName.equalsIgnoreCase(managerName)) {
                return getInt(u.get("user_id"), 1);
            }
        }
        return 1;
    }

    private static int getShopIdForRetailer(int userId) {
        List<Object> users = loadJsonArray("users.json");
        Map<String, Object> matchedUser = null;
        for (Object obj : users) {
            Map<String, Object> u = (Map<String, Object>) obj;
            if (getInt(u.get("user_id"), 0) == userId) {
                matchedUser = u;
                break;
            }
        }
        if (matchedUser == null) return 1;
        
        String username = getString(matchedUser.get("username"), "").toLowerCase();
        String fullName = getString(matchedUser.get("full_name"), "").toLowerCase();
        
        List<Object> shops = loadJsonArray("shops.json");
        for (Object obj : shops) {
            Map<String, Object> s = (Map<String, Object>) obj;
            String mgr = getString(s.get("manager_name"), "").toLowerCase();
            if (mgr.contains(username) || username.contains(mgr) || mgr.contains(fullName) || fullName.contains(mgr)) {
                return getInt(s.get("shop_id"), 1);
            }
        }
        return 1;
    }

    // --- CONVERSIONS HELPERS ---

    private static String getString(Object obj, String def) {
        return obj != null ? obj.toString() : def;
    }

    private static int getInt(Object obj, int def) {
        if (obj instanceof Number) return ((Number) obj).intValue();
        if (obj instanceof String) {
            try { return Integer.parseInt(((String) obj).trim()); } catch (Exception e) {}
        }
        return def;
    }

    private static long getLong(Object obj, long def) {
        if (obj instanceof Number) return ((Number) obj).longValue();
        if (obj instanceof String) {
            try { return Long.parseLong(((String) obj).trim()); } catch (Exception e) {}
        }
        return def;
    }

    private static double getDouble(Object obj, double def) {
        if (obj instanceof Number) return ((Number) obj).doubleValue();
        if (obj instanceof String) {
            try { return Double.parseDouble(((String) obj).trim()); } catch (Exception e) {}
        }
        return def;
    }

    private static boolean getBoolean(Object obj, boolean def) {
        if (obj instanceof Boolean) return (Boolean) obj;
        if (obj instanceof String) return Boolean.parseBoolean(((String) obj).trim());
        return def;
    }

    // --- HTTP COMM HELPERS ---

    private static String readBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void sendJsonResponse(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendErrorResponse(HttpExchange exchange, int status, String errorMsg) throws IOException {
        Map<String, Object> err = new LinkedHashMap<>();
        err.put("success", false);
        err.put("error", errorMsg);
        sendJsonResponse(exchange, status, Json.stringify(err));
    }

    private static Map<String, String> parseQueryParams(String query) {
        Map<String, String> map = new HashMap<>();
        if (query == null || query.isEmpty()) return map;
        for (String param : query.split("&")) {
            String[] entry = param.split("=", 2);
            String key = entry[0];
            String value = entry.length > 1 ? entry[1] : "";
            try {
                map.put(key, URLDecoder.decode(value, StandardCharsets.UTF_8.toString()));
            } catch (UnsupportedEncodingException e) {
                map.put(key, value);
            }
        }
        return map;
    }

    // --- CUSTOM SELF-CONTAINED JSON ENGINE ---
    private static class Json {
        public static Object parse(String json) {
            if (json == null) return null;
            return new Parser(json.trim()).parseValue();
        }

        private static class Parser {
            private final String src;
            private int pos = 0;

            Parser(String src) { this.src = src; }

            private char peek() {
                while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) {
                    pos++;
                }
                return pos < src.length() ? src.charAt(pos) : '\0';
            }

            private char next() {
                char c = peek();
                if (pos < src.length()) pos++;
                return c;
            }

            Object parseValue() {
                char c = peek();
                if (c == '{') return parseObject();
                if (c == '[') return parseArray();
                if (c == '"') return parseString();
                if (c == 't' || c == 'f') return parseBoolean();
                if (c == 'n') {
                    pos += 4;
                    return null;
                }
                if (Character.isDigit(c) || c == '-') return parseNumber();
                return null;
            }

            Map<String, Object> parseObject() {
                next(); // '{'
                Map<String, Object> map = new LinkedHashMap<>();
                while (peek() != '}') {
                    String key = parseString();
                    peek(); next(); // ':'
                    Object val = parseValue();
                    map.put(key, val);
                    if (peek() == ',') next();
                }
                next(); // '}'
                return map;
            }

            List<Object> parseArray() {
                next(); // '['
                List<Object> list = new ArrayList<>();
                while (peek() != ']') {
                    list.add(parseValue());
                    if (peek() == ',') next();
                }
                next(); // ']'
                return list;
            }

            String parseString() {
                next(); // '"'
                StringBuilder sb = new StringBuilder();
                while (pos < src.length() && src.charAt(pos) != '"') {
                    char c = src.charAt(pos++);
                    if (c == '\\') {
                        char esc = src.charAt(pos++);
                        if (esc == 'n') sb.append('\n');
                        else if (esc == 't') sb.append('\t');
                        else if (esc == 'r') sb.append('\r');
                        else if (esc == '"') sb.append('"');
                        else if (esc == '\\') sb.append('\\');
                        else sb.append(esc);
                    } else {
                        sb.append(c);
                    }
                }
                pos++; // '"'
                return sb.toString();
            }

            Boolean parseBoolean() {
                if (peek() == 't') {
                    pos += 4;
                    return true;
                } else {
                    pos += 5;
                    return false;
                }
            }

            Number parseNumber() {
                int start = pos;
                while (pos < src.length()) {
                    char c = src.charAt(pos);
                    if (Character.isDigit(c) || c == '.' || c == '-' || c == '+' || c == 'e' || c == 'E') {
                        pos++;
                    } else {
                        break;
                    }
                }
                String numStr = src.substring(start, pos);
                if (numStr.contains(".")) {
                    return Double.parseDouble(numStr);
                }
                return Long.parseLong(numStr);
            }
        }

        public static String stringify(Object obj) {
            StringBuilder sb = new StringBuilder();
            stringifyValue(obj, sb);
            return sb.toString();
        }

        private static void stringifyValue(Object obj, StringBuilder sb) {
            if (obj == null) {
                sb.append("null");
            } else if (obj instanceof String) {
                sb.append('"').append(escape((String) obj)).append('"');
            } else if (obj instanceof Boolean || obj instanceof Number) {
                sb.append(obj.toString());
            } else if (obj instanceof Map) {
                sb.append("{");
                Map<?, ?> map = (Map<?, ?>) obj;
                boolean first = true;
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    if (!first) sb.append(",");
                    first = false;
                    sb.append('"').append(escape(entry.getKey().toString())).append("\":");
                    stringifyValue(entry.getValue(), sb);
                }
                sb.append("}");
            } else if (obj instanceof List) {
                sb.append("[");
                List<?> list = (List<?>) obj;
                boolean first = true;
                for (Object item : list) {
                    if (!first) sb.append(",");
                    first = false;
                    stringifyValue(item, sb);
                }
                sb.append("]");
            } else {
                sb.append('"').append(escape(obj.toString())).append('"');
            }
        }

        private static String escape(String s) {
            return s.replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", "\\n")
                    .replace("\r", "\\r")
                    .replace("\t", "\\t");
        }
    }
}
