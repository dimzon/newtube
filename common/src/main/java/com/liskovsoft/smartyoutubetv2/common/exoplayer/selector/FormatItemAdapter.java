package com.liskovsoft.smartyoutubetv2.common.exoplayer.selector;

import androidx.annotation.Keep;

import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.track.MediaTrack;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.track.TrackFormat;

import java.io.IOException;

/**
 * Persists {@link FormatItem} as a readable JSON object (fields of the exo track) instead of the
 * comma separated legacy spec.
 */
@Keep
public class FormatItemAdapter extends TypeAdapter<FormatItem> {
    @Override
    public void write(JsonWriter out, FormatItem value) throws IOException {
        if (value == null) {
            out.nullValue();
            return;
        }

        int rendererIndex = -1;
        String id = null;
        String codecs = null;
        int width = -1;
        int height = -1;
        float frameRate = -1;
        String language = null;
        boolean isPreset = false;
        int bitrate = -1;
        boolean isDrc = false;

        MediaTrack track = value.getTrack();
        if (track != null) {
            rendererIndex = track.rendererIndex;
            isPreset = track.isPreset;
            TrackFormat format = track.format;
            if (format != null) {
                id = format.id;
                codecs = format.codecs;
                width = format.width;
                height = format.height;
                frameRate = format.frameRate;
                language = format.language;
                bitrate = format.bitrate;
                isDrc = format.isDrc;
            }
        }

        out.beginObject();
        out.name("type").value(value.getType());
        out.name("rendererIndex").value(rendererIndex);
        out.name("id").value(id);
        out.name("codecs").value(codecs);
        out.name("width").value(width);
        out.name("height").value(height);
        out.name("frameRate").value(frameRate);
        out.name("language").value(language);
        out.name("preset").value(isPreset);
        out.name("bitrate").value(bitrate);
        out.name("drc").value(isDrc);
        out.endObject();
    }

    @Override
    public FormatItem read(JsonReader in) throws IOException {
        if (in.peek() == JsonToken.NULL) {
            in.nextNull();
            return null;
        }

        int type = 0;
        int rendererIndex = -1;
        String id = null;
        String codecs = null;
        int width = -1;
        int height = -1;
        float frameRate = -1;
        String language = null;
        boolean isPreset = false;
        int bitrate = -1;
        boolean isDrc = false;

        in.beginObject();

        while (in.hasNext()) {
            switch (in.nextName()) {
                case "type":
                    type = in.nextInt();
                    break;
                case "rendererIndex":
                    rendererIndex = in.nextInt();
                    break;
                case "id":
                    id = nextStringOrNull(in);
                    break;
                case "codecs":
                    codecs = nextStringOrNull(in);
                    break;
                case "width":
                    width = in.nextInt();
                    break;
                case "height":
                    height = in.nextInt();
                    break;
                case "frameRate":
                    frameRate = (float) in.nextDouble();
                    break;
                case "language":
                    language = nextStringOrNull(in);
                    break;
                case "preset":
                    isPreset = in.nextBoolean();
                    break;
                case "bitrate":
                    bitrate = in.nextInt();
                    break;
                case "drc":
                    isDrc = in.nextBoolean();
                    break;
                default:
                    in.skipValue();
                    break;
            }
        }

        in.endObject();

        if (rendererIndex == -1) {
            rendererIndex = type;
        }

        return ExoFormatItem.from(type, rendererIndex, id, codecs, width, height, frameRate, language,
                isPreset, bitrate, isDrc);
    }

    private static String nextStringOrNull(JsonReader in) throws IOException {
        if (in.peek() == JsonToken.NULL) {
            in.nextNull();
            return null;
        }

        return in.nextString();
    }
}
