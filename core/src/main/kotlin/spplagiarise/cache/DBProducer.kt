package spplagiarise.cache

import jakarta.inject.Singleton

import org.mapdb.DB
import org.mapdb.DBMaker
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.inject.Disposes
import jakarta.enterprise.inject.Produces

@ApplicationScoped
class DBProducer {

    /** One for the application, as the file is locked while it is open. */
    @Produces
    @Singleton
    fun produceDB(): DB {
        return DBMaker.fileDB(System.getProperty("spplagiarise.cache", "db.blob"))
                .make()
    }

    fun dispose(@Disposes db: DB) {
        db.commit()
        db.close()
    }
}