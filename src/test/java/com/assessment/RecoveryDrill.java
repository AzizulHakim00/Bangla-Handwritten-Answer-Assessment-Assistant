package com.assessment;

import com.assessment.service.*;
import com.mongodb.client.*;
import com.mongodb.client.model.IndexOptions;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.bson.Document;
import org.bson.json.*;
import org.springframework.data.mongodb.core.MongoTemplate;
import static org.junit.jupiter.api.Assertions.*;

/** Test-only, isolated, quiescent replica set. Archive never touches application storage. */
final class RecoveryDrill {
    private static final JsonWriterSettings EXACT = JsonWriterSettings.builder().outputMode(JsonMode.EXTENDED).build();

    static void run(MongoTemplate source, DocumentService files, Path temp, String id, byte[] original,
                    byte[] report, byte[] rubric) throws Exception {
        var backup = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(backup)) {
            for (String name : source.getDb().listCollectionNames()) {
                var collection = source.getCollection(name);
                var data = new Document("rows", collection.find().into(new ArrayList<>()))
                    .append("indexes", collection.listIndexes().into(new ArrayList<>()));
                add(zip,"db/"+name, data.toJson(EXACT).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            try (var paths = Files.walk(files.storage)) {
                for (var p : paths.filter(Files::isRegularFile).toList())
                    add(zip,"storage/"+files.storage.relativize(p).toString().replace((char)92,'/'), Files.readAllBytes(p));
            }
        }
        var key = KeyGenerator.getInstance("AES").generateKey();
        var cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
        var params = new GCMParameterSpec(128,cipher.getIV());
        Path archive = Files.write(temp.resolve("synthetic.gcm"),cipher.doFinal(backup.toByteArray()));
        byte[] broken = Files.readAllBytes(archive);
        cipher.init(Cipher.DECRYPT_MODE,key,params);
        assertThrows(AEADBadTagException.class, () -> cipher.doFinal(Arrays.copyOf(broken,broken.length-1)));
        cipher.init(Cipher.DECRYPT_MODE,key,params);
        byte[] verified = cipher.doFinal(Files.readAllBytes(archive));
        Path storage = Files.createDirectory(temp.resolve("fresh"));
        String db = "p33_recovery_" + UUID.randomUUID().toString().replace("-","");
        try (var client = MongoClients.create(System.getenv("P33_TEST_MONGO_URI"))) {
            var target = new MongoTemplate(client, db);
            assertTrue(target.getCollectionNames().isEmpty());
            try {
                try (var zip = new ZipInputStream(new ByteArrayInputStream(verified))) {
                    ZipEntry entry;
                    while ((entry=zip.getNextEntry())!=null) {
                        var name=entry.getName();
                        if (name.startsWith("storage/")) {
                            Path dest=storage.resolve(name.substring(8)).normalize();
                            assertTrue(dest.startsWith(storage));
                            Files.createDirectories(dest.getParent());
                            Files.write(dest,zip.readAllBytes(),StandardOpenOption.CREATE_NEW);
                        } else {
                            assertTrue(name.startsWith("db/"));
                            String collection=name.substring(3);
                            var dump=Document.parse(new String(zip.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
                            target.getDb().createCollection(collection);
                            var restored=target.getCollection(collection);
                            var rows=dump.getList("rows",Document.class);
                            if (!rows.isEmpty()) restored.insertMany(rows);
                            assertEquals(rows.size(),restored.countDocuments());
                            for (var index : dump.getList("indexes",Document.class)) {
                                if ("_id_".equals(index.getString("name"))) continue;
                                restored.createIndex(index.get("key",Document.class),new IndexOptions()
                                    .name(index.getString("name")).unique(index.getBoolean("unique",false)));
                            }
                            assertEquals(dump.getList("indexes",Document.class).size(),
                                restored.listIndexes().into(new ArrayList<>()).size());
                        }
                    }
                }
                assertEquals(source.getCollectionNames(),target.getCollectionNames());
                var restoredFiles = new DocumentService(storage.toString());
                var restored = new WorkspaceService(target,new WorkspacePrivacy(restoredFiles),true).read("school");
                var script = restored.scripts.stream().filter(s -> id.equals(s.get("id"))).findFirst().orElseThrow();
                assertArrayEquals(original,restoredFiles.original(script));
                assertEquals(2, ((List<?>)script.get("approvedRevisions")).size());
                assertFalse(((List<?>)script.get("appeals")).isEmpty());
                assertFalse(restored.audit.isEmpty());
                assertFalse(restored.rubrics.isEmpty());
                checkBundle(restoredFiles,report);
                checkBundle(restoredFiles,rubric);
                System.out.println("RECOVERY PASS fresh MongoDB, indexes, files, revisions, appeal and signatures");
            } finally {
                target.getDb().drop();
            }
        }
    }

    private static void add(ZipOutputStream zip,String name,byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    private static void checkBundle(DocumentService files,byte[] bundle) throws Exception {
        Map<String,byte[]> parts = new HashMap<>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bundle))) {
            ZipEntry e;
            while ((e=zip.getNextEntry())!=null) parts.put(e.getName(),zip.readAllBytes());
        }
        byte[] manifest=parts.remove("manifest.json"), signature=parts.remove("manifest.sig");
        parts.remove("public-key.pem");
        assertEquals(1,parts.size());
        new ArtifactSigner(files).verify("school",parts.values().iterator().next(),manifest,signature);
    }
}
