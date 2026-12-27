"""Scale icon, frame, overlay and duration alpha in the hash-checked 1.7.6 HUD."""
def spans(raw):
    start = raw.index(b'function _M:handleEffect(')
    end = raw.index(b'function _M:displayParty(',start)
    a = b'(self.places.buffs.a or 1)'
    pos = start
    result = []
    for line in raw[start:end].splitlines(keepends=True):
        call = line.strip()
        if b'display_entity:toScreen(' in call:
            patch = call[:-1] + b', ' + a + b')'
        elif b'UI:drawFrame(self.buffs_base' in call or b'core.display.drawQuad(x+4, y+4, 32, 32,' in call or b'._tex:toScreenFull(' in call:
            if call.endswith(b'._tex_h)'):
                patch = call[:-1] + b', 1, 1, 1, ' + a + b')'
            else:
                prefix, opacity = call[:-1].rsplit(b', ',1)
                if opacity not in (b'255',b'170 - flash * 30',b'1',b'0.7'):
                    raise ValueError(call)
                patch = prefix + b', (' + opacity + b') * ' + a + b')'
        else:
            pos += len(line)
            continue
        result.append((pos+line.index(call),len(call),patch))
        pos += len(line)
    if len(result)!=18:raise ValueError('unexpected number of status draws: '+str(len(result)))
    return result
