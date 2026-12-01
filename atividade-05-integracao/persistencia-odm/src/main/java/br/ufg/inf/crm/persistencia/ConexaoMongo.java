package br.ufg.inf.crm.persistencia;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import dev.morphia.Datastore;
import dev.morphia.Morphia;
import dev.morphia.config.MorphiaConfig;

import java.util.List;

/** Conexão com o MongoDB e configuração do Datastore do Morphia (o ODM). */
public class ConexaoMongo implements AutoCloseable {

    private final MongoClient cliente;
    private final Datastore datastore;

    public ConexaoMongo(String mongoUrl, String banco) {
        this.cliente = MongoClients.create(mongoUrl);
        // Morphia mapeia as classes @Entity do pacote e cria os índices (@Indexed) automaticamente
        MorphiaConfig config = MorphiaConfig.load()
                .database(banco)
                .packages(List.of("br.ufg.inf.crm.modelo"))
                .applyIndexes(true);
        this.datastore = Morphia.createDatastore(cliente, config);
    }

    public Datastore datastore() {
        return datastore;
    }

    @Override
    public void close() {
        cliente.close();
    }
}
