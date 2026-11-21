import javax.sound.midi.*;
import java.io.File;

public class TestPlayRealMidi {
    public static void main(String[] args) {
        try {
            System.out.println("Starting Sequencer test...");
            Sequencer seq1 = MidiSystem.getSequencer(); // connected=true
            seq1.open();
            System.out.println("Seq1 open, transmitters: " + seq1.getTransmitters().size());
            for (Transmitter t : seq1.getTransmitters()) {
                System.out.println("  Transmitter receiver: " + t.getReceiver());
            }

            File midiFile = new File("E:/BosSing/Songs/1001 BosSing Demo - BosSing.mid");
            if (!midiFile.exists()) {
                midiFile = new File("E:/BosSing/assets/sounds/test.mid");
            }
            System.out.println("Using midi: " + midiFile.getAbsolutePath());
            Sequence sequence = MidiSystem.getSequence(midiFile);
            seq1.setSequence(sequence);
            seq1.start();
            System.out.println("Playing for 3 seconds...");
            Thread.sleep(3000);
            seq1.stop();
            seq1.close();
            System.out.println("Done seq1 test.");
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }
}
