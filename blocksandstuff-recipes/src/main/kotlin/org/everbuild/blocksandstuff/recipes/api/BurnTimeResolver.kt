package org.everbuild.blocksandstuff.recipes.api

import net.kyori.adventure.key.Key
import net.minestom.server.coordinate.Point
import net.minestom.server.instance.Instance
import org.everbuild.twaddle.datapack_primitives.context.DataContext
import org.everbuild.twaddle.datapack_primitives.context.withEnvironment
import org.everbuild.twaddle.datapack_primitives.number_provider.NumberProviderDeclaration
import java.util.concurrent.ThreadLocalRandom
import java.util.function.BiFunction
import java.util.function.Function

fun interface BurnTimeResolver {
    /**
     * Resolves a named fuel burn time in ticks for the furnace at [position].
     * Return null to use BAS's built-in lookup, or zero to disable the fuel.
     */
    fun resolve(key: Key, instance: Instance, position: Point): Int?

    companion object {
        /**
         * Looks up a provider each time a furnace takes fuel. A null result uses the built-in
         * lookup. The default context supplies the instance's environment attributes; provide
         * a fresh context for providers that need additional values or predicate resolvers.
         */
        @JvmStatic
        @JvmOverloads
        fun fromProviders(
            providerFor: Function<Key, NumberProviderDeclaration<Int>?>,
            context: BiFunction<Instance, Point, DataContext> = BiFunction { instance, _ ->
                DataContext().withEnvironment(instance)
            },
        ): BurnTimeResolver = BurnTimeResolver { key, instance, position ->
            providerFor.apply(key)?.get(context.apply(instance, position), ThreadLocalRandom.current())
        }
    }
}
