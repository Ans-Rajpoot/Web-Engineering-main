/**
 * SyncBazar Real-time Analysis Client Controllers
 */

const currentUser = checkAuth();
let reportModal = null;

$(document).ready(function() {
    if (currentUser) {
        // Initialize Ticking Clock (Replicates Python update_time after loop)
        startAnalysisClock();

        // Initialize Bootstrap Alert Modal
        reportModal = new bootstrap.Modal(document.getElementById('reportAlertModal'));

        // Load stats for Overview tab
        loadAnalysisStats();
    }
});

// Start real-time digital ticking clock in the header
function startAnalysisClock() {
    function tick() {
        const now = new Date();
        const year = now.getFullYear();
        const month = (now.getMonth() + 1).toString().padStart(2, '0');
        const date = now.getDate().toString().padStart(2, '0');
        const hours = now.getHours().toString().padStart(2, '0');
        const minutes = now.getMinutes().toString().padStart(2, '0');
        const seconds = now.getSeconds().toString().padStart(2, '0');

        const formatted = `${year}-${month}-${date} ${hours}:${minutes}:${seconds}`;
        $("#analysis-clock").text(formatted);
    }
    
    tick();
    setInterval(tick, 1000);
}

// Load statistics for Overview Tab (replicating create_overview_tab)
function loadAnalysisStats() {
    try {
        const data = LocalDB.getStats();
        renderOverviewTab(data);
    } catch (err) {
        console.error("Failed to load analysis overview:", err);
        $("#analysis-summary-pre").text("Failed to load overview data.");
    }
}

// Render Overview tab stat cards and formatted summary block
function renderOverviewTab(data) {
    const cards = [
        { title: "Total Inventory Value", value: formatCurrency(data.total_value), color: "#27ae60" },
        { title: "Total Items", value: data.total_items.toLocaleString(), color: "#3498db" },
        { title: "Total Shops", value: data.total_shops.toLocaleString(), color: "#9b59b6" },
        { title: "Low Stock Items", value: data.low_stock.toLocaleString(), color: "#f39c12" },
        { title: "Out of Stock", value: data.out_of_stock.toLocaleString(), color: "#e74c3c" }
    ];

    let gridHtml = "";
    cards.forEach(card => {
        gridHtml += `
            <div class="col-md-4 col-sm-6 col-12">
                <div class="card p-3 shadow-sm text-center border-0 text-white animate-fade-in" style="background-color: ${card.color}; border-radius: 10px;">
                    <div class="card-body">
                        <h6 class="card-subtitle mb-2 opacity-75 font-weight-semibold" style="font-size: 0.85rem; text-transform: uppercase;">${card.title}</h6>
                        <h2 class="card-title fw-bold mb-0" style="font-size: 1.8rem; letter-spacing: -0.5px;">${card.value}</h2>
                    </div>
                </div>
            </div>
        `;
    });
    $("#analysis-stats-grid").html(gridHtml);

    // Formatted terminal text block (exact layout match of summary_text in analysis_view.py)
    const itemsNeedingAttention = data.low_stock + data.out_of_stock;
    const summaryText = `📊 Inventory Summary:
───────────────────────
• Total Inventory Value: ${formatCurrency(data.total_value)}
• Total Items in System: ${data.total_items.toLocaleString()}
• Connected Shops: ${data.total_shops}
• Items Needing Attention: ${itemsNeedingAttention}`;

    $("#analysis-summary-pre").text(summaryText);
}

// Load Inventory Analysis report terminal (exact replica of create_inventory_tab calculation)
function loadInventoryAnalysisReport() {
    try {
        const items = LocalDB.getItems();
        renderAnalysisReportTerminal(items);
    } catch (err) {
        console.error("Failed to load inventory for report:", err);
        $("#analysis-terminal-pre").text("❌ Failed to compile statistical reports.");
    }
}

// Render dynamic statistical text layout (matches create_inventory_tab in Python)
function renderAnalysisReportTerminal(items) {
    if (!items || items.length === 0) {
        $("#analysis-terminal-pre").text("No inventory records found. Add items to compile a report.");
        return;
    }

    const totalItems = items.length;
    let totalQuantity = 0;
    let totalValue = 0;

    let outOfStockCount = 0;
    let lowStockCount = 0;
    let inStockCount = 0;

    const itemValues = [];

    items.forEach(item => {
        totalQuantity += item.quantity;
        totalValue += item.total_value;

        // Threshold counting
        if (item.quantity === 0) {
            outOfStockCount++;
        } else if (item.quantity < item.reorder_level) {
            lowStockCount++;
        } else {
            inStockCount++;
        }

        // Store item value context
        itemValues.push({
            name: item.item_name,
            value: item.total_value,
            quantity: item.quantity
        });
    });

    // Formatting timestamp
    const now = new Date();
    const timestampStr = now.getFullYear() + '-' + 
                         (now.getMonth() + 1).toString().padStart(2, '0') + '-' + 
                         now.getDate().toString().padStart(2, '0') + ' ' + 
                         now.getHours().toString().padStart(2, '0') + ':' + 
                         now.getMinutes().toString().padStart(2, '0') + ':' + 
                         now.getSeconds().toString().padStart(2, '0');

    const avgValue = totalValue / totalItems;

    let reportText = `📈 Inventory Analysis Report
────────────────────────────
Report Generated: ${timestampStr}

📊 Basic Statistics:
• Total Products: ${totalItems.toLocaleString()}
• Total Quantity: ${totalQuantity.toLocaleString()} units
• Total Inventory Value: ${formatCurrency(totalValue)}
• Average Value per Item: ${formatCurrency(avgValue)}

🏷️ Stock Status Analysis:
• In Stock: ${inStockCount} items (${(inStockCount / totalItems * 100).toFixed(1)}%)
• Low Stock: ${lowStockCount} items (${(lowStockCount / totalItems * 100).toFixed(1)}%)
• Out of Stock: ${outOfStockCount} items (${(outOfStockCount / totalItems * 100).toFixed(1)}%)

⚠️ Recommendations:
`;

    if (lowStockCount > 0) {
        reportText += `• ${lowStockCount} items need immediate restocking\n`;
    }
    if (outOfStockCount > 0) {
        reportText += `• ${outOfStockCount} items are completely out of stock\n`;
    }
    if (lowStockCount === 0 && outOfStockCount === 0) {
        reportText += `• All items are sufficiently stocked. Excellent!\n`;
    }

    reportText += `\n💰 Top 5 Most Valuable Items:
─────────────────────────────\n`;

    // Sort descending by value
    itemValues.sort((a, b) => b.value - a.value);

    // Fetch top 5 (similar to Python slice item_values[:5])
    const topFive = itemValues.slice(0, 5);
    topFive.forEach((item, index) => {
        reportText += `${index + 1}. ${item.name}: ${item.quantity} units = ${formatCurrency(item.value)}\n`;
    });

    $("#analysis-terminal-pre").text(reportText);
}

// Replicate Tkinter showinfo dialog for report downloads
function triggerReportAlert(reportName) {
    $("#report-modal-body-text").text(`${reportName} generated successfully!`);
    reportModal.show();
}

// Generates and downloads a physical report file (.txt)
function generateAndDownloadReport(reportType) {
    const items = LocalDB.getItems();
    let fileContent = "";
    let filename = "";
    
    const now = new Date();
    const timestampStr = now.getFullYear() + '-' + 
                         (now.getMonth() + 1).toString().padStart(2, '0') + '-' + 
                         now.getDate().toString().padStart(2, '0') + ' ' + 
                         now.getHours().toString().padStart(2, '0') + ':' + 
                         now.getMinutes().toString().padStart(2, '0') + ':' + 
                         now.getSeconds().toString().padStart(2, '0');

    if (reportType === 'inventory') {
        filename = `syncbazar_inventory_report_${now.getTime()}.txt`;
        fileContent += `========================================================================\n`;
        fileContent += `                    SYNCBAZAR COMPLETE INVENTORY REPORT\n`;
        fileContent += `========================================================================\n`;
        fileContent += `Generated: ${timestampStr}\n\n`;
        
        if (items.length === 0) {
            fileContent += `No inventory records found. Add items to compile a report.\n`;
        } else {
            // Header table
            fileContent += String("ID").padEnd(6) + 
                           String("Item Name").padEnd(25) + 
                           String("Category").padEnd(15) + 
                           String("Stock").padEnd(8) + 
                           String("Price").padEnd(12) + 
                           String("Total Value").padEnd(12) + "\n";
            fileContent += `------------------------------------------------------------------------\n`;
            
            items.forEach(item => {
                fileContent += String(item.item_id).padEnd(6) + 
                               String(item.item_name).padEnd(25) + 
                               String(item.category).padEnd(15) + 
                               String(item.quantity).padEnd(8) + 
                               formatCurrency(item.unit_price).padEnd(12) + 
                               formatCurrency(item.total_value).padEnd(12) + "\n";
            });
            fileContent += `------------------------------------------------------------------------\n`;
            
            const totalValue = items.reduce((acc, item) => acc + item.total_value, 0);
            const totalQty = items.reduce((acc, item) => acc + item.quantity, 0);
            fileContent += `Total Products: ${items.length} types\n`;
            fileContent += `Total Stock: ${totalQty} units\n`;
            fileContent += `Total Inventory Value: ${formatCurrency(totalValue)}\n`;
        }
    } 
    else if (reportType === 'valuation') {
        filename = `syncbazar_stock_valuation_${now.getTime()}.txt`;
        fileContent += `========================================================================\n`;
        fileContent += `                    SYNCBAZAR FINANCIAL STOCK VALUATION\n`;
        fileContent += `========================================================================\n`;
        fileContent += `Generated: ${timestampStr}\n\n`;

        if (items.length === 0) {
            fileContent += `No inventory records found. Add items to compile a report.\n`;
        } else {
            const totalValue = items.reduce((acc, item) => acc + item.total_value, 0);
            const totalQty = items.reduce((acc, item) => acc + item.quantity, 0);
            const avgValue = totalValue / items.length;

            fileContent += `1. OVERALL VALUATION METRICS\n`;
            fileContent += `----------------------------------------\n`;
            fileContent += `• Total Stock Count     : ${totalQty} units\n`;
            fileContent += `• Active Product Lines : ${items.length} types\n`;
            fileContent += `• Total Stock Value    : ${formatCurrency(totalValue)}\n`;
            fileContent += `• Average Value / Line  : ${formatCurrency(avgValue)}\n\n`;

            fileContent += `2. ASSET DISTRIBUTION (BY CATEGORY)\n`;
            fileContent += `----------------------------------------\n`;
            const categories = {};
            items.forEach(item => {
                categories[item.category] = (categories[item.category] || 0) + item.total_value;
            });
            for (const cat in categories) {
                fileContent += `• ${cat.padEnd(20)}: ${formatCurrency(categories[cat])}\n`;
            }
            
            fileContent += `\n3. TOP 5 HIGH-VALUE ASSETS\n`;
            fileContent += `----------------------------------------\n`;
            const sortedItems = [...items].sort((a, b) => b.total_value - a.total_value);
            sortedItems.slice(0, 5).forEach((item, index) => {
                fileContent += `${index + 1}. ${item.item_name.padEnd(20)}: ${item.quantity} units x ${formatCurrency(item.unit_price)} = ${formatCurrency(item.total_value)}\n`;
            });
        }
    } 
    else if (reportType === 'lowstock') {
        filename = `syncbazar_low_stock_alert_${now.getTime()}.txt`;
        fileContent += `========================================================================\n`;
        fileContent += `                    SYNCBAZAR LOW STOCK ALERTS REPORT\n`;
        fileContent += `========================================================================\n`;
        fileContent += `Generated: ${timestampStr}\n\n`;

        const lowStockItems = items.filter(item => item.quantity < item.reorder_level || item.quantity === 0);

        if (lowStockItems.length === 0) {
            fileContent += `✨ EXCELLENT! No items are currently at or below their reorder levels.\n`;
        } else {
            fileContent += `⚠️ CRITICAL: The following ${lowStockItems.length} items need immediate restocking:\n\n`;
            fileContent += String("ID").padEnd(6) + 
                           String("Item Name").padEnd(25) + 
                           String("Current Stock").padEnd(15) + 
                           String("Reorder Level").padEnd(15) + 
                           String("Status").padEnd(15) + "\n";
            fileContent += `------------------------------------------------------------------------\n`;

            lowStockItems.forEach(item => {
                const status = item.quantity === 0 ? "OUT OF STOCK" : "LOW STOCK";
                fileContent += String(item.item_id).padEnd(6) + 
                               String(item.item_name).padEnd(25) + 
                               String(item.quantity).padEnd(15) + 
                               String(item.reorder_level).padEnd(15) + 
                               status.padEnd(15) + "\n";
            });
            fileContent += `------------------------------------------------------------------------\n`;
            fileContent += `Recommendation: Please contact your respective suppliers immediately to refill these stock levels.\n`;
        }
    }

    // Trigger Browser Text File Download
    const blob = new Blob([fileContent], { type: 'text/plain;charset=utf-8;' });
    const link = document.createElement("a");
    if (link.download !== undefined) {
        const url = URL.createObjectURL(blob);
        link.setAttribute("href", url);
        link.setAttribute("download", filename);
        link.style.visibility = 'hidden';
        document.body.appendChild(link);
        link.click();
        document.body.removeChild(link);
    }

    // Show bootstrap alert popup as well
    triggerReportAlert(reportType.charAt(0).toUpperCase() + reportType.slice(1) + ' report');
}
