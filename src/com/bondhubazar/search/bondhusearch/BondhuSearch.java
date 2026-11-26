
package com.bondhubazar.search.bondhusearch;

// প্রয়োজনীয় Java ক্লাস
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// App Inventor ক্লাস
import com.google.appinventor.components.annotations.Extension;
import com.google.appinventor.components.annotations.SimpleFunction;
import com.google.appinventor.components.annotations.SimpleEvent;

import com.google.appinventor.components.runtime.AndroidNonvisibleComponent;
import com.google.appinventor.components.runtime.ComponentContainer;
import com.google.appinventor.components.runtime.EventDispatcher;
import com.google.appinventor.components.runtime.util.YailList;

@Extension(
    description = "Bondhu Bazar Smart Product Search"
)

public class BondhuSearch extends AndroidNonvisibleComponent {

    // সব Product রাখার Map
    private LinkedHashMap<String, ProductInfo> products =
        new LinkedHashMap<>();

    // Product-এর তথ্য রাখার Class
    private static class ProductInfo {

        String id;
        String name;
        String aliases;
        String category;

        ProductInfo(
            String id,
            String name,
            String aliases,
            String category
        ) {
            this.id = id;
            this.name = name;
            this.aliases = aliases;
            this.category = category;
        }
    }

    // Search Result-এর তথ্য
    private static class SearchResult {

        ProductInfo product;
        int score;

        SearchResult(ProductInfo product, int score) {
            this.product = product;
            this.score = score;
        }
    }

    // Constructor
    public BondhuSearch(ComponentContainer container) {
        super(container.$form());
    }

    // ==================================
    // ১. Product যোগ করা
    // ==================================

    @SimpleFunction(
        description = "Add product to search database"
    )
    public boolean AddProduct(
        String id,
        String name,
        String aliases,
        String category
    ) {

        if (id == null || id.trim().isEmpty() ||
            name == null || name.trim().isEmpty()) {

            ErrorOccurred("Product ID and name are required");
            return false;
        }

        String productId = id.trim();

        ProductInfo product = new ProductInfo(
            productId,
            name.trim(),
            aliases == null ? "" : aliases,
            category == null ? "" : category
        );

        products.put(productId, product);

        ProductAdded(productId);

        return true;
    }

    // ==================================
    // ২. Product মুছে ফেলা
    // ==================================

    @SimpleFunction(
        description = "Remove product from search database"
    )
    public boolean RemoveProduct(String id) {

        if (id == null) {
            return false;
        }

        ProductInfo removed = products.remove(id.trim());

        if (removed != null) {
            ProductRemoved(id.trim());
            return true;
        }

        return false;
    }

    // ==================================
    // ৩. সব Product মুছে ফেলা
    // ==================================

    @SimpleFunction(
        description = "Clear search database"
    )
    public void ClearProducts() {

        products.clear();

        ProductsCleared();
    }

    // ==================================
    // ৪. Product সংখ্যা
    // ==================================

    @SimpleFunction(
        description = "Get total product count"
    )
    public int GetProductCount() {

        return products.size();
    }

    // ==================================
    // ৫. Search Normalization
    // ==================================

    private String Normalize(String text) {

        if (text == null) {
            return "";
        }

        // ছোট হাতের অক্ষরে রূপান্তর
        String value = text.toLowerCase(Locale.ROOT);

        // Space ও সাধারণ চিহ্ন সরানো
        value = value.replaceAll("[\\s\\p{Punct}]+", "");

        return value.trim();
    }

    // ==================================
    // ৬. দুটি শব্দের মধ্যে বানানের পার্থক্য
    // ==================================

    private int EditDistance(String first, String second) {

        int m = first.length();
        int n = second.length();

        // বড় শব্দের জন্য অপ্রয়োজনীয় হিসাব বন্ধ
        if (Math.abs(m - n) > 2) {
            return 3;
        }

        int[][] dp = new int[m + 1][n + 1];

        for (int i = 0; i <= m; i++) {
            dp[i][0] = i;
        }

        for (int j = 0; j <= n; j++) {
            dp[0][j] = j;
        }

        for (int i = 1; i <= m; i++) {

            for (int j = 1; j <= n; j++) {

                int cost = first.charAt(i - 1) ==
                           second.charAt(j - 1) ? 0 : 1;

                int deletion = dp[i - 1][j] + 1;

                int insertion = dp[i][j - 1] + 1;

                int substitution =
                    dp[i - 1][j - 1] + cost;

                dp[i][j] = Math.min(
                    deletion,
                    Math.min(insertion, substitution)
                );
            }
        }

        return dp[m][n];
    }

    // ==================================
    // ৭. দুটি শব্দের Match পরীক্ষা
    // ==================================

    private int MatchScore(String query, String target) {

        if (query.isEmpty() || target.isEmpty()) {
            return -1;
        }

        // একদম একই হলে
        if (query.equals(target)) {
            return 0;
        }

        // একটি অন্যটির মধ্যে থাকলে
        if (target.contains(query) || query.contains(target)) {
            return 1;
        }

        // ছোটখাটো বানান ভুল
        int distance = EditDistance(query, target);

        int allowedDistance = query.length() <= 4 ? 1 : 2;

        if (distance <= allowedDistance) {
            return 2 + distance;
        }

        return -1;
    }

    // ==================================
    // ৮. Alias পরীক্ষা
    // ==================================

    private int GetProductScore(
        String query,
        ProductInfo product
    ) {

        String normalizedName = Normalize(product.name);

        int bestScore = MatchScore(query, normalizedName);

        // Alias আলাদা করার চিহ্ন |
        String[] aliasList = product.aliases.split("\\|");

        for (String alias : aliasList) {

            String normalizedAlias = Normalize(alias);

            int score = MatchScore(query, normalizedAlias);

            if (score >= 0 &&
                (bestScore < 0 || score < bestScore)) {

                bestScore = score;
            }
        }

        return bestScore;
    }

    // ==================================
    // ৯. Product Search
    // ==================================

    @SimpleFunction(
        description = "Search products by name or alias"
    )
    public YailList SearchProducts(String searchText) {

        ArrayList<SearchResult> results = new ArrayList<>();

        String query = Normalize(searchText);

        if (query.isEmpty()) {
            SearchCompleted(0);
            return YailList.makeEmptyList();
        }

        // প্রতিটি Product পরীক্ষা
        for (Map.Entry<String, ProductInfo> entry :
             products.entrySet()) {

            ProductInfo product = entry.getValue();

            int score = GetProductScore(query, product);

            if (score >= 0) {

                results.add(
                    new SearchResult(product, score)
                );
            }
        }

        // সবচেয়ে ভালো Match আগে দেখানো
        java.util.Collections.sort(
            results,
            new java.util.Comparator<SearchResult>() {

                @Override
                public int compare(
                    SearchResult first,
                    SearchResult second
                ) {

                    return Integer.compare(
                        first.score,
                        second.score
                    );
                }
            }
        );

        // App Inventor List তৈরি
        ArrayList<Object> output = new ArrayList<>();

        for (SearchResult result : results) {

            ArrayList<Object> row = new ArrayList<>();

            row.add(result.product.id);
            row.add(result.product.name);
            row.add(result.product.category);

            output.add(YailList.makeList(row));
        }

        SearchCompleted(results.size());

        return YailList.makeList(output);
    }

    // ==================================
    // ১০. Category অনুযায়ী Search
    // ==================================

    @SimpleFunction(
        description = "Search products inside a category"
    )
    public YailList SearchByCategory(
        String searchText,
        String category
    ) {

        ArrayList<SearchResult> results = new ArrayList<>();

        String query = Normalize(searchText);
        String selectedCategory = Normalize(category);

        if (query.isEmpty() || selectedCategory.isEmpty()) {
            return YailList.makeEmptyList();
        }

        for (ProductInfo product : products.values()) {

            if (!Normalize(product.category).equals(
                selectedCategory
            )) {
                continue;
            }

            int score = GetProductScore(query, product);

            if (score >= 0) {

                results.add(
                    new SearchResult(product, score)
                );
            }
        }

        java.util.Collections.sort(
            results,
            new java.util.Comparator<SearchResult>() {

                @Override
                public int compare(
                    SearchResult first,
                    SearchResult second
                ) {

                    return Integer.compare(
                        first.score,
                        second.score
                    );
                }
            }
        );

        ArrayList<Object> output = new ArrayList<>();

        for (SearchResult result : results) {

            ArrayList<Object> row = new ArrayList<>();

            row.add(result.product.id);
            row.add(result.product.name);
            row.add(result.product.category);

            output.add(YailList.makeList(row));
        }

        SearchCompleted(results.size());

        return YailList.makeList(output);
    }

    // ==================================
    // ১১. Search Event
    // ==================================

    @SimpleEvent(
        description = "Triggered after search is completed"
    )
    public void SearchCompleted(int resultCount) {

        EventDispatcher.dispatchEvent(
            this,
            "SearchCompleted",
            resultCount
        );
    }

    // ==================================
    // ১২. Product Added Event
    // ==================================

    @SimpleEvent(
        description = "Triggered when product is added"
    )
    public void ProductAdded(String id) {

        EventDispatcher.dispatchEvent(
            this,
            "ProductAdded",
            id
        );
    }

    // ==================================
    // ১৩. Product Removed Event
    // ==================================

    @SimpleEvent(
        description = "Triggered when product is removed"
    )
    public void ProductRemoved(String id) {

        EventDispatcher.dispatchEvent(
            this,
            "ProductRemoved",
            id
        );
    }

    // ==================================
    // ১৪. Products Cleared Event
    // ==================================

    @SimpleEvent(
        description = "Triggered when products are cleared"
    )
    public void ProductsCleared() {

        EventDispatcher.dispatchEvent(
            this,
            "ProductsCleared"
        );
    }

    // ==================================
    // ১৫. Error Event
    // ==================================

    @SimpleEvent(
        description = "Triggered when an error occurs"
    )
    public void ErrorOccurred(String message) {

        EventDispatcher.dispatchEvent(
            this,
            "ErrorOccurred",
            message
        );
    }
}
