package Controller.music;

import Model.music.MusicSettingsFile;

import Model.music.MusicLibrary;

import View.music.MusicPlayerView;
import javafx.application.Platform;
import javafx.scene.control.Button;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static testsupport.MusicFxTestSupport.*;

@EnabledIfSystemProperty(named="sloth.fx.tests", matches="true")
class MusicLibraryIntegrationTest {
    @TempDir Path folder;
    private final List<Rig> rigs = new ArrayList<>();
    private final List<MusicController> controllers = new ArrayList<>();
    private record Rig(MusicService music, MusicSettingsController settings) { }
    private Path root() { return folder.resolve("app/tracks"); }
    private MusicSettingsFile file() { return new MusicSettingsFile(folder.resolve("app/settings.properties")); }
    private Path source(String name, String content) throws Exception {
        return Files.writeString(folder.resolve(name), content);
    }
    private Rig open(MusicLibrary library, boolean nativeAudio) throws Exception {
        return fx(() -> {
            var music = nativeAudio ? new MusicService() : new MusicService(path -> new Player(), () ->
                    assertTrue(Platform.isFxApplicationThread()));
            var rig = new Rig(music, new MusicSettingsController(music, file(), library));
            rigs.add(rig);
            return rig;
        });
    }
    private Rig open() throws Exception { return open(new MusicLibrary(root()), false); }
    private void close(Rig rig) throws Exception {
        fx(() -> { rig.settings.close(); rig.music.close(); return null; });
    }
    @AfterEach void cleanup() throws Exception {
        fx(() -> { controllers.forEach(MusicController::close); return null; });
        for (Rig rig : rigs) close(rig);
    }
    @Test void addButtonImportsAndPersistsOwnedPathsAndRestartSurvivesDeletedAndMovedSources() throws Exception {
        Path first = source("أغنية.mp3", "first"), second = source("שיר.mp3", "second");
        Rig rig = open(); waitFor(rig.settings::isLoaded);
        fx(() -> {
            var view = new MusicPlayerView();
            controllers.add(new MusicController(rig.music, view, window -> List.of(first, second), rig.settings));
            ((Button)view.getRoot().lookup("#music-add")).fire();
            rig.music.setVolume(0.31);
            return null;
        });
        waitFor(() -> !rig.settings.isImporting() && rig.music.tracks().size()==2);
        List<Path> owned = fx(() -> List.copyOf(rig.music.tracks()));
        close(rig);
        assertEquals(owned, file().load().settings().tracks());
        for (Path path : owned) assertTrue(path.startsWith(root().toRealPath()));
        Files.delete(first); Files.move(second, folder.resolve("moved.mp3"));
        Rig next = open(); waitFor(next.settings::isLoaded);
        fx(() -> {
            assertEquals(owned, next.music.tracks()); assertEquals(0.31,next.music.volume());
            assertTrue(next.music.play()); assertTrue(next.music.next()); assertTrue(next.music.previous());
            return null;
        });
    }
    @Test void oldExternalPlaylistIsMigratedAndSavedBeforeNextStartup() throws Exception {
        Path first=source("old.mp3","audio");
        assertTrue(file().save(new MusicSettingsFile.Settings(List.of(first),0.27)).saved());
        Rig rig=open(); waitFor(rig.settings::isLoaded);
        Path owned=fx(() -> rig.music.tracks().getFirst());
        assertNotEquals(first,owned); assertEquals(List.of(owned),file().load().settings().tracks());
        assertEquals("audio",Files.readString(owned)); close(rig); Files.delete(first);
        Rig next=open(); waitFor(next.settings::isLoaded);
        assertEquals(List.of(owned),fx(() -> List.copyOf(next.music.tracks())));
        assertEquals("",fx(next.settings::error));
    }
    @Test void slowImportRunsOffUiAndDoesNotInterruptCurrentPlayback() throws Exception {
        Path first=source("first.mp3","first"), second=source("second.mp3","second");
        CountDownLatch copying=new CountDownLatch(1),release=new CountDownLatch(1);
        AtomicBoolean onUi=new AtomicBoolean(true);
        var library=Model.music.TestMusicLibraries.withCopy(root(),(from,to)->{
            onUi.set(Platform.isFxApplicationThread()); copying.countDown();
            try { if(!release.await(5,TimeUnit.SECONDS)) throw new java.io.IOException("timeout"); }
            catch(InterruptedException ex){Thread.currentThread().interrupt();throw new java.io.InterruptedIOException();}
            Files.copy(from,to,StandardCopyOption.REPLACE_EXISTING);
        });
        Rig rig=open(library,false); waitFor(rig.settings::isLoaded);
        try {
            fx(() -> { rig.music.addTracks(List.of(first)); rig.music.play(); rig.settings.importTracks(List.of(second));return null; });
            assertTrue(copying.await(5,TimeUnit.SECONDS));
            fx(() -> { assertTrue(rig.settings.isImporting()); assertEquals(first,rig.music.currentTrack());
                assertEquals(MusicService.Status.PLAYING,rig.music.status()); rig.music.setVolume(0.41);return null; });
            assertFalse(onUi.get());
        } finally { release.countDown(); }
        waitFor(() -> !rig.settings.isImporting());
        assertEquals(first,fx(rig.music::currentTrack));
    }
    @Test void failedImportKeepsSuccessfulSongsAndWarningSurvivesAutosave() throws Exception {
        Path good=source("good.mp3","good"); Rig rig=open();waitFor(rig.settings::isLoaded);
        fx(() -> {rig.settings.importTracks(List.of(good,folder.resolve("missing.mp3")));return null;});
        waitFor(() -> !rig.settings.isImporting() && rig.music.tracks().size()==1);
        fx(() -> {rig.music.setVolume(0.22);return null;});
        close(rig);
        assertEquals(1,file().load().settings().tracks().size());
        assertTrue(fx(rig.settings::error).contains("missing.mp3"));
    }
    @Test void closeDuringSlowSecondFileSavesFirstCompletedCopyAndLatestVolume() throws Exception {
        Path first=source("first.mp3","first"),second=source("second.mp3","second");
        CountDownLatch secondStarted=new CountDownLatch(1),cancelled=new CountDownLatch(1);
        var library=Model.music.TestMusicLibraries.withCopy(root(),(from,to)->{
            if(from.getFileName().equals(second.getFileName())) {
                secondStarted.countDown();
                try {Thread.sleep(15000);}
                catch(InterruptedException ex){cancelled.countDown();Thread.currentThread().interrupt();
                    throw new java.io.InterruptedIOException("cancelled second file");}
            }
            Files.copy(from,to,StandardCopyOption.REPLACE_EXISTING);
        });
        Rig rig=open(library,false);waitFor(rig.settings::isLoaded);
        fx(() -> {rig.settings.importTracks(List.of(first,second));rig.music.setVolume(0.37);return null;});
        assertTrue(secondStarted.await(5,TimeUnit.SECONDS));
        long before=System.nanoTime();close(rig);
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-before)<2000);
        assertTrue(cancelled.await(2,TimeUnit.SECONDS));
        var saved=file().load();assertTrue(saved.succeeded());
        assertEquals(0.37,saved.settings().volume());assertEquals(1,saved.settings().tracks().size());
        Path owned=saved.settings().tracks().getFirst();assertNotEquals(first,owned);
        assertEquals("first",Files.readString(owned));
        try(var files=Files.walk(root())){assertFalse(files.anyMatch(path->path.toString().endsWith(".tmp")));}
        Files.delete(first);
        Rig next=open();waitFor(next.settings::isLoaded);
        assertEquals(List.of(owned),fx(()->List.copyOf(next.music.tracks())));
        assertEquals(0.37,fx(next.music::volume));
    }

    @Test void closeSavesCompletedCopiesEvenWhenSecondReadIgnoresInterruption() throws Exception {
        Path first=source("first.mp3","first"),second=source("second.mp3","second");
        CountDownLatch secondStarted=new CountDownLatch(1),release=new CountDownLatch(1),finished=new CountDownLatch(1);
        var library=Model.music.TestMusicLibraries.withCopy(root(),(from,to)->{
            if(from.getFileName().equals(second.getFileName())) {
                secondStarted.countDown();
                boolean released=false;
                while(!released) {try{release.await();released=true;}catch(InterruptedException ignored){}}
                finished.countDown();
            }
            Files.copy(from,to,StandardCopyOption.REPLACE_EXISTING);
        });
        Rig rig=open(library,false);waitFor(rig.settings::isLoaded);
        fx(()->{rig.settings.importTracks(List.of(first,second));rig.music.setVolume(0.48);return null;});
        assertTrue(secondStarted.await(5,TimeUnit.SECONDS));
        try {
            close(rig);
            var saved=file().load();assertTrue(saved.succeeded());assertEquals(0.48,saved.settings().volume());
            assertEquals(1,saved.settings().tracks().size());
            assertEquals("first",Files.readString(saved.settings().tracks().getFirst()));
        } finally {release.countDown();}
        assertTrue(finished.await(5,TimeUnit.SECONDS));
    }

    @Test void removeButtonPersistsRemovalAndMissingSongIsNotReportedNextStartup() throws Exception {
        Path missing=folder.resolve("missing.mp3");
        assertTrue(file().save(new MusicSettingsFile.Settings(List.of(missing),0.5)).saved());
        Rig rig=open();waitFor(rig.settings::isLoaded);
        fx(()->{
            var view=new MusicPlayerView();controllers.add(new MusicController(rig.music,view,rig.settings));
            var list=(javafx.scene.control.ListView<?>)view.getRoot().lookup("#music-playlist");
            list.getSelectionModel().select(0);
            ((Button)view.getRoot().lookup("#music-remove")).fire();return null;
        });
        close(rig);assertTrue(file().load().settings().tracks().isEmpty());
        Rig next=open();waitFor(next.settings::isLoaded);
        assertEquals("",fx(next.settings::error));assertTrue(fx(()->next.music.tracks().isEmpty()));
    }

    @Test void removingImportedSongCannotBeUndoneByALaterVolumeAutosave() throws Exception {
        Path first=source("first.mp3","first"),second=source("second.mp3","second");
        Rig rig=open();waitFor(rig.settings::isLoaded);
        fx(()->{rig.settings.importTracks(List.of(first,second));return null;});
        waitFor(()->!rig.settings.isImporting()&&rig.music.tracks().size()==2);
        Path owned=fx(()->rig.music.tracks().getFirst());
        fx(()->{rig.settings.removeTrack(owned);rig.music.setVolume(0.62);return null;});
        close(rig);assertEquals(1,file().load().settings().tracks().size());
        assertFalse(file().load().settings().tracks().contains(owned));assertTrue(Files.exists(owned));
        Rig next=open();waitFor(next.settings::isLoaded);
        assertEquals(1,fx(()->next.music.tracks().size()));assertEquals(0.62,fx(next.music::volume));
    }

    @Test void removingASongDuringAnotherImportIsNotUndoneByTheLateBatchCallback() throws Exception {
        Path first=source("first.mp3","first"),second=source("second.mp3","second");
        var initial=new MusicLibrary(root()).importTracks(List.of(first));
        Path owned=initial.storedTracks().getFirst();
        assertTrue(file().save(new MusicSettingsFile.Settings(List.of(owned),0.5)).saved());
        CountDownLatch copying=new CountDownLatch(1),release=new CountDownLatch(1);
        var slow=Model.music.TestMusicLibraries.withCopy(root(),(from,to)->{
            copying.countDown();
            try {if(!release.await(5,TimeUnit.SECONDS))throw new java.io.IOException("timeout");}
            catch(InterruptedException ex){throw new java.io.InterruptedIOException();}
            Files.copy(from,to,StandardCopyOption.REPLACE_EXISTING);
        });
        Rig rig=open(slow,false);waitFor(rig.settings::isLoaded);
        try {
            fx(()->{rig.settings.importTracks(List.of(owned,second));return null;});
            assertTrue(copying.await(5,TimeUnit.SECONDS));
            fx(()->{rig.settings.removeTrack(owned);return null;});
        } finally {release.countDown();}
        waitFor(()->!rig.settings.isImporting());
        assertFalse(fx(()->rig.music.tracks().contains(owned)));close(rig);
        assertEquals(1,file().load().settings().tracks().size());
        assertFalse(file().load().settings().tracks().contains(owned));
    }

    @Test void bulkImportErrorsUseOneLineWithAllDetailsInTooltip() throws Exception {
        var missing=new ArrayList<Path>();for(int i=0;i<15;i++)missing.add(folder.resolve("missing"+i+".mp3"));
        Rig rig=open();waitFor(rig.settings::isLoaded);
        MusicPlayerView view=fx(()->{var v=new MusicPlayerView();controllers.add(new MusicController(rig.music,v,rig.settings));return v;});
        fx(()->{rig.settings.importTracks(missing);return null;});
        waitFor(()->!rig.settings.isImporting()&&!rig.settings.error().isBlank());
        fx(()->{var label=(javafx.scene.control.Label)view.getRoot().lookup("#music-error");
            assertEquals("15 songs could not be imported",label.getText());
            assertFalse(label.isWrapText());assertEquals(15,label.getTooltip().getText().lines().count());return null;});
    }

    @Test void unavailableOldSourceIsRetainedAndReportedRatherThanErased() throws Exception {
        Path absent=folder.resolve("absent.mp3");
        assertTrue(file().save(new MusicSettingsFile.Settings(List.of(absent),0.5)).saved());
        Rig rig=open(); waitFor(rig.settings::isLoaded);
        assertEquals(List.of(absent),fx(() -> List.copyOf(rig.music.tracks())));
        assertTrue(fx(rig.settings::error).contains("absent.mp3"));
        assertEquals(List.of(absent),file().load().settings().tracks());
    }
    @Test void providedMp3CopiesReallyPlayAfterSourceCopiesDisappearAndAfterRestart() throws Exception {
        String a=System.getProperty("sloth.music.test.first"), b=System.getProperty("sloth.music.test.second");
        assumeTrue(a!=null && b!=null,"Provide both local MP3 fixture properties");
        Path first=Files.copy(Path.of(a),folder.resolve("first.mp3"));
        Path second=Files.copy(Path.of(b),folder.resolve("second.mp3"));
        Rig rig=open(new MusicLibrary(root()),true);waitFor(rig.settings::isLoaded);
        fx(() -> {rig.music.setVolume(0);rig.settings.importTracks(List.of(first,second));return null;});
        waitFor(() -> !rig.settings.isImporting() && rig.music.tracks().size()==2);
        Files.delete(first);Files.move(second,folder.resolve("moved.mp3"));
        fx(() -> {assertTrue(rig.music.play());return null;});
        waitFor(() -> rig.music.status()==MusicService.Status.PLAYING);
        fx(() -> {assertTrue(rig.music.next());return null;});
        waitFor(() -> rig.music.status()==MusicService.Status.PLAYING);
        close(rig);
        Rig next=open(new MusicLibrary(root()),true);waitFor(next.settings::isLoaded);
        fx(() -> {assertEquals(0,next.music.volume());assertEquals(2,next.music.tracks().size());
            assertTrue(next.music.play());return null;});
        waitFor(() -> next.music.status()==MusicService.Status.PLAYING);
        fx(() -> {assertTrue(next.music.next());return null;});
        waitFor(() -> next.music.status()==MusicService.Status.PLAYING);
    }
    private static class Player implements MusicService.Playback {
        MusicService.Status state=MusicService.Status.READY;
        Consumer<MusicService.Status> listener=ignored -> {};
        public void play(){state=MusicService.Status.PLAYING;listener.accept(state);}
        public void pause(){state=MusicService.Status.PAUSED;listener.accept(state);}
        public void setVolume(double v){} public void dispose(){}
        public MusicService.Status status(){return state;} public String error(){return null;}
        public void onStatus(Consumer<MusicService.Status> l){listener=l;}
        public void onError(Consumer<String> l){}
    }
}
