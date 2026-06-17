import java.io.*;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

public class ServerTest {

    private static final String BASE_DIR = new File(System.getProperty("user.dir"), "SyncBazar").getAbsolutePath();
    private static final String API_URL = "http://localhost:5000";
    private static final HttpClient client = HttpClient.newHttpClient();

    private static Map<String, String> backups = new HashMap<>();
    private static int testsRun = 0;
    private static int testsFailed = 0;

    public static void main(String[] args) {
        System.out.println("==================================================");
        System.out.println("Running SyncBazar Pure Java Integration Test Suite");
        System.out.println("==================================================");

        try {
            runTest("testLoginSuccess", () -> testLoginSuccess());
            runTest("testLoginFailure", () -> testLoginFailure());
            runTest("testGetStats", () -> testGetStats());
            runTest("testGetItems", () -> testGetItems());
            runTest("testAddItem", () -> testAddItem());
            runTest("testUpdateItem", () -> testUpdateItem());
            runTest("testDeleteItem", () -> testDeleteItem());
            runTest("testRegisterSuccess", () -> testRegisterSuccess());
            runTest("testRegisterDuplicateUsername", () -> testRegisterDuplicateUsername());
            runTest("testCustomerProducts", () -> testCustomerProducts());
            runTest("testCreateCustomerOrder", () -> testCreateCustomerOrder());
            runTest("testB2BStockTransferRequests", () -> testB2BStockTransferRequests());
            runTest("testRegisterAdminProhibited", () -> testRegisterAdminProhibited());
            runTest("testLoginBlockedWhenSuspended", () -> testLoginBlockedWhenSuspended());
            runTest("testAdminUserCrud", () -> testAdminUserCrud());
            runTest("testAdminUserCrudProtectSuperadmin", () -> testAdminUserCrudProtectSuperadmin());
            runTest("testAdminSettings", () -> testAdminSettings());
            runTest("testUpdateShop", () -> testUpdateShop());
            runTest("testDeleteShop", () -> testDeleteShop());
            runTest("testFilteredGetItems", () -> testFilteredGetItems());
            runTest("testB2BRequestsTransactionFields", () -> testB2BRequestsTransactionFields());
            runTest("testAddItemAlternativeKeys", () -> testAddItemAlternativeKeys());
        } catch (Exception e) {
            e.printStackTrace();
        }

        System.out.println("--------------------------------------------------");
        System.out.println(String.format("Ran %d tests. Failed: %d", testsRun, testsFailed));
        if (testsFailed == 0) {
            System.out.println("OK (100% Passed)");
        } else {
            System.out.println("FAILURES DETECTED");
            System.exit(1);
        }
    }

    private static void runTest(String name, RunnableTest test) {
        setUp();
        testsRun++;
        try {
            test.run();
            System.out.println(String.format("[PASS] %s", name));
        } catch (Throwable e) {
            testsFailed++;
            System.out.println(String.format("[FAIL] %s", name));
            e.printStackTrace();
        } finally {
            tearDown();
        }
    }

    interface RunnableTest {
        void run() throws Exception;
    }

    // --- SETUP & TEARDOWN ---

    private static void setUp() {
        // Backup existing files
        backups.clear();
        String[] files = {"items.json", "shops.json", "activities.json", "users.json", "orders.json", "network_requests.json", "chats.json", "settings.json"};
        for (String file : files) {
            File f = new File(BASE_DIR + "/json", file);
            if (f.exists()) {
                try {
                    backups.put(file, Files.readString(f.toPath(), StandardCharsets.UTF_8));
                } catch (IOException e) {
                    backups.put(file, "");
                }
            } else {
                backups.put(file, "");
            }
        }
        // Seed fresh databases
        saveJsonRaw("users.json", "[" +
            "{\"user_id\":1,\"username\":\"superadmin\",\"password\":\"admin123\",\"full_name\":\"Platform Super Administrator\",\"role\":\"admin\",\"status\":\"Active\"}," +
            "{\"user_id\":2,\"username\":\"admin\",\"password\":\"admin123\",\"full_name\":\"Administrator\",\"role\":\"retailer\",\"status\":\"Active\"}" +
            "]");
        saveJsonRaw("items.json", "[{\"item_id\":1,\"item_name\":\"Test Laptop\",\"category\":\"Electronics\",\"sku\":\"ELEC-001\",\"quantity\":10,\"reorder_level\":5,\"unit_price\":1000.0,\"location\":\"Warehouse A\",\"supplier\":\"Supplier A\",\"shop_id\":1,\"retailer_id\":2}]");
        saveJsonRaw("shops.json", "[{\"shop_id\":1,\"shop_name\":\"Test Store\",\"location\":\"Karachi\",\"manager_name\":\"Ahmed\",\"phone\":\"0300-1234567\",\"email\":\"test@syncbazar.com\",\"status\":\"Active\"}]");
        saveJsonRaw("activities.json", "[]");
        saveJsonRaw("orders.json", "[]");
        saveJsonRaw("network_requests.json", "[]");
        saveJsonRaw("chats.json", "[]");
        saveJsonRaw("settings.json", "{\"maintenance_mode\":false,\"auto_approve_b2b\":false,\"enable_notifications\":true}");    }

    private static void tearDown() {
        for (Map.Entry<String, String> entry : backups.entrySet()) {
            if (entry.getValue().isEmpty()) {
                new File(BASE_DIR + "/json", entry.getKey()).delete();
            } else {
                saveJsonRaw(entry.getKey(), entry.getValue());
            }
        }
    }

    private static void saveJsonRaw(String filename, String json) {
        File file = new File(BASE_DIR + "/json", filename);
        file.getParentFile().mkdirs();
        try {
            Files.writeString(file.toPath(), json, StandardCharsets.UTF_8);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static String loadJsonRaw(String filename) {
        File file = new File(BASE_DIR + "/json", filename);
        if (!file.exists()) return "";
        try {
            return Files.readString(file.toPath(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    // --- HTTP COMM HELPERS ---

    private static HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(API_URL + path))
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(String path, String json) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(API_URL + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> put(String path, String json) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(API_URL + path))
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> delete(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(API_URL + path))
                .DELETE()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    // --- TEST CASES ---

    private static void testLoginSuccess() throws Exception {
        HttpResponse<String> res = post("/api/login", "{\"username\":\"admin\",\"password\":\"admin123\"}");
        assertEquals(res.statusCode(), 200);
        assertTrue(res.body().contains("\"success\":true"));
        assertTrue(res.body().contains("\"username\":\"admin\""));
    }

    private static void testLoginFailure() throws Exception {
        HttpResponse<String> res = post("/api/login", "{\"username\":\"admin\",\"password\":\"wrongpassword\"}");
        assertEquals(res.statusCode(), 401);
        assertTrue(res.body().contains("\"success\":false"));
    }

    private static void testGetStats() throws Exception {
        HttpResponse<String> res = get("/api/stats");
        assertEquals(res.statusCode(), 200);
        assertTrue(res.body().contains("\"total_items\":1"));
        assertTrue(res.body().contains("\"total_shops\":1"));
    }

    private static void testGetItems() throws Exception {
        HttpResponse<String> res = get("/api/items");
        assertEquals(res.statusCode(), 200);
        assertTrue(res.body().contains("Test Laptop"));
    }

    private static void testAddItem() throws Exception {
        String payload = "{\"item_name\":\"Test Mouse\",\"category\":\"Electronics\",\"sku\":\"ELEC-002\",\"quantity\":50,\"unit_price\":20.0,\"location\":\"Main Store\",\"supplier\":\"Logitech\"}";
        HttpResponse<String> res = post("/api/items?userId=1", payload);
        assertEquals(res.statusCode(), 200);
        assertTrue(res.body().contains("\"success\":true"));

        String items = loadJsonRaw("items.json");
        assertTrue(items.contains("Test Mouse"));
    }

    private static void testUpdateItem() throws Exception {
        String payload = "{\"item_name\":\"Updated Laptop\",\"category\":\"Electronics\",\"sku\":\"ELEC-001\",\"quantity\":8,\"unit_price\":1050.0,\"location\":\"Warehouse A\",\"supplier\":\"Supplier A\"}";
        HttpResponse<String> res = put("/api/items/1?userId=1", payload);
        assertEquals(res.statusCode(), 200);

        String items = loadJsonRaw("items.json");
        assertTrue(items.contains("Updated Laptop"));
        assertTrue(items.contains("\"quantity\":8"));
    }

    private static void testDeleteItem() throws Exception {
        HttpResponse<String> res = delete("/api/items/1?userId=1");
        assertEquals(res.statusCode(), 200);

        String items = loadJsonRaw("items.json");
        assertFalse(items.contains("Test Laptop"));
    }

    private static void testRegisterSuccess() throws Exception {
        String payload = "{\"username\":\"alikhan\",\"password\":\"ali123\",\"full_name\":\"Ali Khan\",\"role\":\"retailer\"}";
        HttpResponse<String> res = post("/api/register", payload);
        assertEquals(res.statusCode(), 200);

        String users = loadJsonRaw("users.json");
        assertTrue(users.contains("alikhan"));
    }

    private static void testRegisterDuplicateUsername() throws Exception {
        String payload = "{\"username\":\"admin\",\"password\":\"newpassword\",\"full_name\":\"Another Admin\",\"role\":\"retailer\"}";
        HttpResponse<String> res = post("/api/register", payload);
        assertEquals(res.statusCode(), 400);
        assertTrue(res.body().contains("Username is already taken"));
    }

    private static void testCustomerProducts() throws Exception {
        HttpResponse<String> res = get("/api/customer/products");
        assertEquals(res.statusCode(), 200);
        assertTrue(res.body().contains("Test Laptop"));
        assertTrue(res.body().contains("Test Store"));
    }

    private static void testCreateCustomerOrder() throws Exception {
        String payload = "{\"user_id\":2,\"username\":\"customer1\",\"items\":[{\"item_id\":1,\"item_name\":\"Test Laptop\",\"quantity\":2,\"price\":1000.0,\"shop_id\":1}],\"total_amount\":2000.0,\"shipping_address\":\"Street 123\",\"payment_method\":\"Cash on Delivery\"}";
        HttpResponse<String> res = post("/api/customer/orders", payload);
        assertEquals(res.statusCode(), 200);

        String items = loadJsonRaw("items.json");
        assertTrue(items.contains("\"quantity\":8")); // 10 - 2 = 8
    }

    private static void testB2BStockTransferRequests() throws Exception {
        String payload = "{\"from_shop_id\":2,\"to_shop_id\":1,\"item_id\":1,\"quantity\":3}";
        HttpResponse<String> res = post("/api/retailer/requests?userId=1", payload);
        assertEquals(res.statusCode(), 200);

        HttpResponse<String> res2 = put("/api/retailer/requests/1?userId=1", "{\"status\":\"Approved\"}");
        assertEquals(res2.statusCode(), 200);

        String items = loadJsonRaw("items.json");
        assertTrue(items.contains("\"quantity\":7")); // Decremented Shop 1
        assertTrue(items.contains("\"quantity\":3")); // Incremented Shop 2
    }

    private static void testRegisterAdminProhibited() throws Exception {
        String payload = "{\"username\":\"selfmadeadmin\",\"password\":\"pass\",\"full_name\":\"Hack Admin\",\"role\":\"admin\"}";
        HttpResponse<String> res = post("/api/register", payload);
        assertEquals(res.statusCode(), 400);
        assertTrue(res.body().contains("Registration is limited to Customer and Retailer roles"));
    }

    private static void testLoginBlockedWhenSuspended() throws Exception {
        saveJsonRaw("users.json", "[{\"user_id\":99,\"username\":\"banneduser\",\"password\":\"banned123\",\"full_name\":\"Suspended\",\"role\":\"retailer\",\"status\":\"Suspended\"}]");
        HttpResponse<String> res = post("/api/login", "{\"username\":\"banneduser\",\"password\":\"banned123\"}");
        assertEquals(res.statusCode(), 403);
        assertTrue(res.body().toLowerCase().contains("suspended"));
    }

    private static void testAdminUserCrud() throws Exception {
        HttpResponse<String> res = get("/api/admin/users");
        assertEquals(res.statusCode(), 200);
        assertTrue(res.body().contains("admin"));

        post("/api/register", "{\"username\":\"retailer1\",\"password\":\"pass\",\"full_name\":\"Retailer One\",\"role\":\"retailer\"}");
        HttpResponse<String> res2 = put("/api/admin/users/3", "{\"full_name\":\"Retailer One Updated\",\"status\":\"Suspended\",\"role\":\"retailer\"}");
        assertEquals(res2.statusCode(), 200);

        String users = loadJsonRaw("users.json");
        assertTrue(users.contains("Retailer One Updated"));
        assertTrue(users.contains("Suspended"));

        HttpResponse<String> res3 = delete("/api/admin/users/3");
        assertEquals(res3.statusCode(), 200);
        String finalUsers = loadJsonRaw("users.json");
        assertFalse(finalUsers.contains("retailer1"));
    }

    private static void testAdminUserCrudProtectSuperadmin() throws Exception {
        HttpResponse<String> res = put("/api/admin/users/1", "{\"status\":\"Suspended\"}");
        assertEquals(res.statusCode(), 400);

        HttpResponse<String> res2 = put("/api/admin/users/1", "{\"role\":\"customer\"}");
        assertEquals(res2.statusCode(), 400);

        HttpResponse<String> res3 = delete("/api/admin/users/1");
        assertEquals(res3.statusCode(), 400);
    }

    private static void testAdminSettings() throws Exception {
        HttpResponse<String> res = get("/api/admin/settings");
        assertEquals(res.statusCode(), 200);

        HttpResponse<String> res2 = post("/api/admin/settings", "{\"maintenance_mode\":true,\"auto_approve_b2b\":true,\"enable_notifications\":false}");
        assertEquals(res2.statusCode(), 200);

        String settings = loadJsonRaw("settings.json");
        assertTrue(settings.contains("\"maintenance_mode\":true"));
    }

    // --- CUSTOM ASSERTIONS ---

    private static void assertEquals(int actual, int expected) {
        if (actual != expected) {
            throw new AssertionError(String.format("Expected %d, but got %d", expected, actual));
        }
    }

    private static void assertTrue(boolean val) {
        if (!val) {
            throw new AssertionError("Value is not true");
        }
    }

    private static void assertFalse(boolean val) {
        if (val) {
            throw new AssertionError("Value is not false");
        }
    }

    private static void testUpdateShop() throws Exception {
        String payload = "{\"shop_name\":\"Updated Shop Name\",\"location\":\"Lahore\",\"manager_name\":\"Ali\",\"phone\":\"0333-1234567\",\"email\":\"updated@syncbazar.com\",\"status\":\"Active\"}";
        HttpResponse<String> res = put("/api/shops/1?userId=1", payload);
        assertEquals(res.statusCode(), 200);

        String shops = loadJsonRaw("shops.json");
        assertTrue(shops.contains("Updated Shop Name"));
        assertTrue(shops.contains("Lahore"));
    }

    private static void testDeleteShop() throws Exception {
        HttpResponse<String> res = delete("/api/shops/1?userId=1");
        assertEquals(res.statusCode(), 200);

        String shops = loadJsonRaw("shops.json");
        assertFalse(shops.contains("Test Store"));
    }

    private static void testFilteredGetItems() throws Exception {
        // Create an item for another retailer (retailer_id = 5)
        saveJsonRaw("items.json", "[" +
            "{\"item_id\":1,\"item_name\":\"Laptop\",\"category\":\"General\",\"sku\":\"L-001\",\"quantity\":10,\"reorder_level\":5,\"unit_price\":1000.0,\"location\":\"A\",\"supplier\":\"A\",\"shop_id\":1,\"retailer_id\":2}," +
            "{\"item_id\":2,\"item_name\":\"Rice\",\"category\":\"General\",\"sku\":\"R-001\",\"quantity\":15,\"reorder_level\":5,\"unit_price\":20.0,\"location\":\"B\",\"supplier\":\"B\",\"shop_id\":2,\"retailer_id\":5}" +
            "]");

        // Fetch without filters
        HttpResponse<String> resAll = get("/api/items");
        assertEquals(resAll.statusCode(), 200);
        assertTrue(resAll.body().contains("Laptop"));
        assertTrue(resAll.body().contains("Rice"));

        // Fetch filtered by retailer_id = 2
        HttpResponse<String> res2 = get("/api/items?retailerId=2");
        assertEquals(res2.statusCode(), 200);
        assertTrue(res2.body().contains("Laptop"));
        assertFalse(res2.body().contains("Rice"));

        // Fetch filtered by retailer_id = 5
        HttpResponse<String> res5 = get("/api/items?retailerId=5");
        assertEquals(res5.statusCode(), 200);
        assertFalse(res5.body().contains("Laptop"));
        assertTrue(res5.body().contains("Rice"));
    }

    private static void testB2BRequestsTransactionFields() throws Exception {
        // Setup shops to match manager names
        saveJsonRaw("shops.json", "[" +
            "{\"shop_id\":1,\"shop_name\":\"Tayyab sons\",\"location\":\"Lahore\",\"manager_name\":\"Tayyab\",\"status\":\"Active\"}," +
            "{\"shop_id\":2,\"shop_name\":\"Talha Sons\",\"location\":\"Lahore\",\"manager_name\":\"Talha\",\"status\":\"Active\"}" +
            "]");
        saveJsonRaw("users.json", "[" +
            "{\"user_id\":7,\"username\":\"tayyab\",\"password\":\"tayyab\",\"full_name\":\"Tayyab\",\"role\":\"retailer\",\"status\":\"Active\"}," +
            "{\"user_id\":8,\"username\":\"talha\",\"password\":\"talha\",\"full_name\":\"Talha\",\"role\":\"retailer\",\"status\":\"Active\"}" +
            "]");

        // Make stock request
        String payload = "{\"from_shop_id\":1,\"to_shop_id\":2,\"item_id\":1,\"quantity\":5}";
        HttpResponse<String> resPost = post("/api/retailer/requests?userId=7", payload);
        assertEquals(resPost.statusCode(), 200);

        // Fetch requests and check transaction fields
        HttpResponse<String> resGet = get("/api/retailer/requests?shopId=1");
        assertEquals(resGet.statusCode(), 200);
        assertTrue(resGet.body().contains("\"from_retailer\":\"Tayyab\""));
        assertTrue(resGet.body().contains("\"to_retailer\":\"Talha Sons\""));
        assertTrue(resGet.body().contains("\"product\":\"Test Laptop\""));
        assertTrue(resGet.body().contains("\"code\":\"REQ-1\""));
    }

    private static void testAddItemAlternativeKeys() throws Exception {
        String payload = "{\"product_name\":\"Test Product Alternative\",\"category\":\"General\",\"quantity\":10,\"price\":29.99,\"supplier\":\"Test Supplier\",\"location\":\"Test Location\"}";
        HttpResponse<String> res = post("/api/items?userId=2", payload);
        assertEquals(res.statusCode(), 200);

        String items = loadJsonRaw("items.json");
        assertTrue(items.contains("Test Product Alternative"));
        assertTrue(items.contains("\"unit_price\":29.99"));
        assertTrue(items.contains("\"retailer_id\":2"));
    }
}
