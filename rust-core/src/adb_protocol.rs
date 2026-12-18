/// Standard ADB wire protocol constants and zero-copy little-endian packet framer.
/// Matches Android `system/core/adb/protocol.txt`.

pub const A_SYNC: u32 = 0x434e_5953;
pub const A_CNXN: u32 = 0x4e58_4e43;
pub const A_OPEN: u32 = 0x4e45_504f;
pub const A_OKAY: u32 = 0x5941_4b4f;
pub const A_CLSE: u32 = 0x4553_4c43;
pub const A_WRTE: u32 = 0x4554_5257;
pub const A_AUTH: u32 = 0x4854_5541;

pub const A_VERSION: u32 = 0x0100_0001;
pub const MAX_PAYLOAD: usize = 1024 * 1024;
pub const HEADER_SIZE: usize = 24;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct AdbHeader {
    pub command: u32,
    pub arg0: u32,
    pub arg1: u32,
    pub length: u32,
    pub checksum: u32,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum FrameError {
    InvalidHeaderLength(usize),
    CorruptMagic { expected: u32, actual: u32 },
    PayloadTooLarge(u32),
    OutputBufferTooSmall { required: usize, available: usize },
}

#[inline]
pub fn checksum(payload: &[u8]) -> u32 {
    payload.iter().fold(0u32, |acc, &b| acc.wrapping_add(b as u32))
}

#[inline]
pub fn encode_into(
    command: u32,
    arg0: u32,
    arg1: u32,
    payload: &[u8],
    out: &mut [u8],
) -> Result<usize, FrameError> {
    if payload.len() > MAX_PAYLOAD {
        return Err(FrameError::PayloadTooLarge(payload.len() as u32));
    }
    let total = HEADER_SIZE + payload.len();
    if out.len() < total {
        return Err(FrameError::OutputBufferTooSmall {
            required: total,
            available: out.len(),
        });
    }

    let crc = checksum(payload);
    let magic = !command;

    out[0..4].copy_from_slice(&command.to_le_bytes());
    out[4..8].copy_from_slice(&arg0.to_le_bytes());
    out[8..12].copy_from_slice(&arg1.to_le_bytes());
    out[12..16].copy_from_slice(&(payload.len() as u32).to_le_bytes());
    out[16..20].copy_from_slice(&crc.to_le_bytes());
    out[20..24].copy_from_slice(&magic.to_le_bytes());
    if !payload.is_empty() {
        out[HEADER_SIZE..total].copy_from_slice(payload);
    }
    Ok(total)
}

pub fn encode_packet(command: u32, arg0: u32, arg1: u32, payload: &[u8]) -> Result<Vec<u8>, FrameError> {
    let mut buf = vec![0u8; HEADER_SIZE + payload.len()];
    encode_into(command, arg0, arg1, payload, &mut buf)?;
    Ok(buf)
}

#[inline]
pub fn decode_header(header_bytes: &[u8]) -> Result<AdbHeader, FrameError> {
    if header_bytes.len() != HEADER_SIZE {
        return Err(FrameError::InvalidHeaderLength(header_bytes.len()));
    }
    let command = u32::from_le_bytes(header_bytes[0..4].try_into().unwrap());
    let arg0 = u32::from_le_bytes(header_bytes[4..8].try_into().unwrap());
    let arg1 = u32::from_le_bytes(header_bytes[8..12].try_into().unwrap());
    let length = u32::from_le_bytes(header_bytes[12..16].try_into().unwrap());
    let crc = u32::from_le_bytes(header_bytes[16..20].try_into().unwrap());
    let magic = u32::from_le_bytes(header_bytes[20..24].try_into().unwrap());

    let expected_magic = !command;
    if magic != expected_magic {
        return Err(FrameError::CorruptMagic {
            expected: expected_magic,
            actual: magic,
        });
    }
    if (length as usize) > MAX_PAYLOAD {
        return Err(FrameError::PayloadTooLarge(length));
    }

    Ok(AdbHeader {
        command,
        arg0,
        arg1,
        length,
        checksum: crc,
    })
}
