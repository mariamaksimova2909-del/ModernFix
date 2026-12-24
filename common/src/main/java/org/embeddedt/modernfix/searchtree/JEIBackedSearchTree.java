package org.embeddedt.modernfix.searchtree;

import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.searchtree.RefreshableSearchTree;
import net.minecraft.world.item.ItemStack;
import org.embeddedt.modernfix.ModernFix;
import org.embeddedt.modernfix.platform.ModernFixPlatformHooks;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Uses JEI to handle search tree lookups.
 *
 * JEI's implementation classes are internal and their package layout differs between
 * releases. Use the public runtime hook and reflectively call the same uncached search
 * method, avoiding compile-time references to JEI implementation classes.
 */
public class JEIBackedSearchTree extends DummySearchTree<ItemStack> {
    private final boolean filteringByTag;
    private String lastSearchText = "";
    private final List<ItemStack> listCache = new ArrayList<>();

    private static Method findMethod(Class<?> type, String name, Class<?>... parameterTypes)
            throws NoSuchMethodException {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Method method = current.getDeclaredMethod(name, parameterTypes);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                // Check the superclass; some JEI releases move the implementation one level up.
            }
        }
        throw new NoSuchMethodException(type.getName() + "#" + name);
    }

    private static Object invokeUncachedSearch(Object filter, String searchText) throws ReflectiveOperationException {
        Method method = findMethod(filter.getClass(), "getIngredientListUncached", String.class);
        return method.invoke(filter, searchText);
    }

    private static Object extractIngredient(Object value) throws ReflectiveOperationException {
        if (value instanceof ItemStack) {
            return value;
        }
        Method method = findMethod(value.getClass(), "getIngredient");
        return method.invoke(value);
    }

    private void addSearchResult(Object value) {
        try {
            Object ingredient = extractIngredient(value);
            if (ingredient instanceof ItemStack stack) {
                listCache.add(stack);
            }
        } catch (ReflectiveOperationException e) {
            ModernFix.LOGGER.error("Could not read an ingredient from the JEI search result", e);
        }
    }

    public JEIBackedSearchTree(boolean filteringByTag) {
        this.filteringByTag = filteringByTag;
    }

    @Override
    public List<ItemStack> search(String searchText) {
        Optional<IJeiRuntime> runtime = JEIRuntimeCapturer.runtime();
        if (runtime.isPresent()) {
            Object ingredientFilter = runtime.get().getIngredientFilter();
            return this.searchJEI(ingredientFilter, searchText);
        }
        // Use the default, dummy implementation when JEI is not ready yet.
        return super.search(searchText);
    }

    private List<ItemStack> searchJEI(Object filter, String searchText) {
        if (!searchText.equals(lastSearchText)) {
            listCache.clear();
            String finalSearchTerm = filteringByTag ? ("$" + searchText) : searchText;
            try {
                Object result = invokeUncachedSearch(filter, finalSearchTerm);
                if (result instanceof Stream<?> stream) {
                    stream.forEach(this::addSearchResult);
                } else if (result instanceof Iterable<?> iterable) {
                    StreamSupport.stream(iterable.spliterator(), false).forEach(this::addSearchResult);
                } else if (result != null && result.getClass().isArray()) {
                    Object[] values = (Object[]) result;
                    Stream.of(values).forEach(this::addSearchResult);
                } else {
                    throw new IllegalStateException("Unexpected JEI search result type: " +
                            (result == null ? "null" : result.getClass().getName()));
                }
                lastSearchText = searchText;
            } catch (ReflectiveOperationException | RuntimeException e) {
                ModernFix.LOGGER.error("Error searching JEI ingredients; using ModernFix's default search tree", e);
                return super.search(searchText);
            }
        }
        return listCache;
    }

    public static final SearchTreeProviderRegistry.Provider PROVIDER = new SearchTreeProviderRegistry.Provider() {
        @Override
        public RefreshableSearchTree<ItemStack> getSearchTree(boolean tag) {
            return new JEIBackedSearchTree(tag);
        }

        @Override
        public boolean canUse() {
            return ModernFixPlatformHooks.INSTANCE.modPresent("jei")
                    && !ModernFixPlatformHooks.INSTANCE.modPresent("emi");
        }

        @Override
        public String getName() {
            return "JEI";
        }
    };
}
